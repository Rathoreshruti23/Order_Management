package com.shrunity.Itfirm.Service;

import com.shrunity.Itfirm.DTO.response.OrderResponse;
import com.shrunity.Itfirm.DTO.response.PaymentStart;
import com.shrunity.Itfirm.DTO.response.PaymentStart.Checkout;
import com.shrunity.Itfirm.Repository.OrderRepository;
import com.shrunity.Itfirm.Service.OrderEmails.News;
import com.shrunity.Itfirm.Service.RazorpayClient.Payment;
import com.shrunity.Itfirm.entity.CustomerOrder;
import com.shrunity.Itfirm.entity.OrderReturn;
import com.shrunity.Itfirm.entity.OrderStatus;
import com.shrunity.Itfirm.entity.PaymentStatus;
import com.shrunity.Itfirm.entity.User;
import com.shrunity.Itfirm.exception.InvalidOrderException;
import com.shrunity.Itfirm.exception.PaymentServiceException;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Semaphore;
import java.util.function.Supplier;

/**
 * Online payments through Razorpay. Whether an order is paid is always read from Razorpay, never taken from the
 * browser. The order stays locked meanwhile, so the customer, an admin and PaymentJob can't act on it at once.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    // Someone who pays in the last second still gets their order
    private static final Duration GRACE = Duration.ofMinutes(2);
    // Banks can confirm a payment late. After this, Razorpay itself returns money that wasn't taken.
    private static final Duration LATE_PAYMENTS = Duration.ofDays(5);

    // How long to wait for Razorpay to answer, before the items of an unpaid order go back on sale without its answer
    private static final Duration GIVE_UP_AFTER = Duration.ofHours(2);
    // Each payment request keeps a database connection while Razorpay answers. This leaves enough for the shop.
    private static final int MAX_AT_ONCE = 4;

    private final Semaphore slots = new Semaphore(MAX_AT_ONCE);
    private final OrderRepository orderRepository;
    private final OrderService orderService;
    private final StockService stockService;
    private final OrderAnnouncer announcer;
    private final RazorpayClient razorpay;

    /** Prepares Razorpay's payment window for the customer's own order. Can be called again to retry. */
    public PaymentStart start(User user, Long orderId) {
        return limited(() -> doStart(user, orderId));
    }

    private PaymentStart doStart(User user, Long orderId) {
        CustomerOrder order = orderService.findOwnForUpdate(user, orderId);
        settle(order); // an earlier attempt may have worked
        if (!OrderStatus.AWAITING_PAYMENT.equals(order.getStatus())) {
            return new PaymentStart(OrderResponse.from(order), null);
        }
        long secondsLeft = Duration.between(Instant.now(), order.payBefore()).toSeconds();
        if (secondsLeft <= 0) {
            throw new InvalidOrderException("The time to pay for this order has run out. Please order again.");
        }
        if (order.getRazorpayOrderId() == null) {
            order.setRazorpayOrderId(razorpay.createOrder(paise(order),
                    "order-" + order.getId() + "-" + Instant.now().getEpochSecond()));
        }
        return new PaymentStart(OrderResponse.from(order), new Checkout(razorpay.keyId(), order.getRazorpayOrderId(),
                paise(order), RazorpayClient.CURRENCY, secondsLeft));
    }

    /** Asks Razorpay whether the customer's own order is paid. */
    public OrderResponse check(User user, Long orderId) {
        return limited(() -> {
            CustomerOrder order = orderService.findOwnForUpdate(user, orderId);
            settle(order);
            return OrderResponse.from(order);
        });
    }

    /** Refuses right away when too many are busy, because waiting would use up a database connection too. */
    private <T> T limited(Supplier<T> work) {
        if (!slots.tryAcquire()) {
            throw new PaymentServiceException("Too many payment requests at once", null);
        }
        try {
            return work.get();
        } finally {
            slots.release();
        }
    }

    /** The next step for an order whose payment isn't settled. Called by PaymentJob. */
    public void process(Long orderId) {
        CustomerOrder order = orderRepository.findForUpdate(orderId).orElseThrow();
        if (PaymentStatus.REFUND_DUE.equals(order.getPaymentStatus())) {
            refund(order);
            return;
        }
        if (order.isPaidOnline() && order.getOrderReturn() != null
                && OrderReturn.REFUND_DUE.equals(order.getOrderReturn().getStatus())) {
            refundReturn(order);
            return;
        }
        settle(order);
        if (!PaymentStatus.UNPAID.equals(order.getPaymentStatus())) {
            return; // settle decided what comes next
        }
        Instant now = Instant.now();
        if (OrderStatus.AWAITING_PAYMENT.equals(order.getStatus())) {
            if (now.isBefore(order.payBefore().plus(GRACE))) {
                order.setPaymentCheckAt(now.plus(Duration.ofMinutes(1)));
                return;
            }
            cancelAndPutBack(order);
        }
        order.setPaymentCheckAt(mayStillBePaid(order, now) ? now.plus(Duration.ofHours(1)) : null);
    }

    /** After a failed step, for example because Razorpay is down or its keys were changed. */
    public void postpone(Long orderId) {
        CustomerOrder order = orderRepository.findForUpdate(orderId).orElseThrow();
        Instant now = Instant.now();
        if (OrderStatus.AWAITING_PAYMENT.equals(order.getStatus())
                && now.isAfter(order.payBefore().plus(GIVE_UP_AFTER))) {
            log.warn("Cancelling order {}: Razorpay can't tell whether it was paid. If it was, it is refunded once "
                    + "Razorpay answers.", orderId);
            cancelAndPutBack(order);
        }
        if (PaymentStatus.UNPAID.equals(order.getPaymentStatus()) && !mayStillBePaid(order, now)) {
            log.error("Giving up on order {}: check in the Razorpay dashboard whether {} was paid, and refund it if so.",
                    orderId, order.getRazorpayOrderId());
            order.setPaymentCheckAt(null);
            return;
        }
        order.setPaymentCheckAt(now.plus(Duration.ofMinutes(10)));
    }

    private void cancelAndPutBack(CustomerOrder order) {
        order.cancel();
        stockService.putBack(order.getItems());
    }

    private static boolean mayStillBePaid(CustomerOrder order, Instant now) {
        return order.getRazorpayOrderId() != null && now.isBefore(order.getCreatedAt().plus(LATE_PAYMENTS));
    }

    /** Looks for a payment and acts on it. Does nothing if there is none, or if one was already found. */
    private void settle(CustomerOrder order) {
        if (order.getRazorpayOrderId() == null || !PaymentStatus.UNPAID.equals(order.getPaymentStatus())) {
            return;
        }
        List<Payment> payments = razorpay.payments(order.getRazorpayOrderId());
        Optional<Payment> taken = payments.stream().filter(p -> "captured".equals(p.status()))
                .max(Comparator.comparing((Payment p) -> covers(p, order)));
        if (!OrderStatus.AWAITING_PAYMENT.equals(order.getStatus())) {
            // Cancelled, and the items may be sold by now. Money that is only authorized goes back by itself.
            taken.ifPresent(p -> refundLater(order, p, News.PAID_TOO_LATE));
            return;
        }
        Optional<Payment> paid = taken.filter(p -> covers(p, order))
                .or(() -> payments.stream().filter(p -> "authorized".equals(p.status()) && covers(p, order)).findFirst()
                        .map(p -> razorpay.capture(p.id(), p.amount())).filter(p -> "captured".equals(p.status())));
        if (paid.isPresent()) {
            order.setRazorpayPaymentId(paid.get().id());
            order.setPaymentStatus(PaymentStatus.PAID);
            order.setPaymentCheckAt(null);
            order.setStatus(OrderStatus.PLACED);
            announcer.announce(News.PLACED, order);
        } else if (taken.isPresent()) {
            log.error("Order {} costs {} paise but payment {} is {} {}. Cancelling and refunding it: check the offers in "
                    + "the Razorpay dashboard.", order.getId(), paise(order), taken.get().id(), taken.get().amount(),
                    taken.get().currency());
            cancelAndPutBack(order);
            refundLater(order, taken.get(), News.CANCELLED_BY_SHOP);
        }
    }

    private void refundLater(CustomerOrder order, Payment payment, News news) {
        order.setRazorpayPaymentId(payment.id());
        order.setPaymentStatus(PaymentStatus.REFUND_DUE);
        order.setPaymentCheckAt(Instant.now());
        announcer.announce(news, order);
    }

    /** It can be more than the total, if the customer pays Razorpay's fee. */
    private static boolean covers(Payment payment, CustomerOrder order) {
        return payment.amount() >= paise(order) && RazorpayClient.CURRENCY.equals(payment.currency());
    }

    private void refund(CustomerOrder order) {
        // Checked first, in case an earlier refund worked but we didn't get to save it
        Payment payment = razorpay.payment(order.getRazorpayPaymentId());
        long left = payment.amount() - payment.amountRefunded();
        if (left > 0) {
            razorpay.refund(payment.id(), left);
        }
        order.setPaymentStatus(PaymentStatus.REFUNDED);
        order.setPaymentCheckAt(null);
    }

    /**
     * Sends back the price of the returned items only. The first run just saves how much had been refunded before, so
     * that a later one can tell an earlier try that worked, but that we didn't get to save, from other refunds.
     */
    private void refundReturn(CustomerOrder order) {
        OrderReturn orderReturn = order.getOrderReturn();
        Payment payment = razorpay.payment(order.getRazorpayPaymentId());
        if (orderReturn.getRefundedBefore() == null) {
            orderReturn.setRefundedBefore(payment.amountRefunded());
            order.setPaymentCheckAt(Instant.now());
            return;
        }
        long due = orderReturn.getRefund() * 100L - (payment.amountRefunded() - orderReturn.getRefundedBefore());
        long left = Math.min(due, payment.amount() - payment.amountRefunded());
        if (left < due) {
            log.warn("Return of order {}: {} paise are due but only {} of payment {} haven't been refunded yet.",
                    order.getId(), due, left, payment.id());
        }
        if (left > 0) {
            razorpay.refund(payment.id(), left);
        }
        orderReturn.setStatus(OrderReturn.REFUNDED);
        order.setPaymentCheckAt(null);
    }

    private static long paise(CustomerOrder order) {
        return order.getTotal() * 100L;
    }
}
