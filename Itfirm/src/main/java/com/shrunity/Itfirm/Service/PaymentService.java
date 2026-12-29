package com.shrunity.Itfirm.Service;

import com.shrunity.Itfirm.DTO.response.OrderResponse;
import com.shrunity.Itfirm.DTO.response.PaymentStart;
import com.shrunity.Itfirm.DTO.response.PaymentStart.Checkout;
import com.shrunity.Itfirm.Repository.OrderRepository;
import com.shrunity.Itfirm.Service.OrderEmails.News;
import com.shrunity.Itfirm.Service.RazorpayClient.Payment;
import com.shrunity.Itfirm.entity.CustomerOrder;
import com.shrunity.Itfirm.entity.OrderStatus;
import com.shrunity.Itfirm.entity.PaymentStatus;
import com.shrunity.Itfirm.entity.User;
import com.shrunity.Itfirm.exception.InvalidOrderException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Online payments through Razorpay. Whether an order is paid is always read from Razorpay, never taken from the
 * browser. The order stays locked meanwhile, so the customer, an admin and PaymentJob can't act on it at once.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class PaymentService {

    // Someone who pays in the last second still gets their order
    private static final Duration GRACE = Duration.ofMinutes(2);
    // Banks can confirm a payment late. After this, Razorpay itself returns money that wasn't taken.
    private static final Duration LATE_PAYMENTS = Duration.ofDays(5);

    private final OrderRepository orderRepository;
    private final OrderService orderService;
    private final StockService stockService;
    private final OrderAnnouncer announcer;
    private final RazorpayClient razorpay;

    /** Prepares Razorpay's payment window for the customer's own order. Can be called again to retry. */
    public PaymentStart start(User user, Long orderId) {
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
        CustomerOrder order = orderService.findOwnForUpdate(user, orderId);
        settle(order);
        return OrderResponse.from(order);
    }

    /** The next step for an order whose payment isn't settled. Called by PaymentJob. */
    public void process(Long orderId) {
        CustomerOrder order = orderRepository.findForUpdate(orderId).orElseThrow();
        if (PaymentStatus.REFUND_DUE.equals(order.getPaymentStatus())) {
            refund(order);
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
            order.cancel();
            stockService.putBack(order.getItems());
        }
        boolean mayStillBePaid = order.getRazorpayOrderId() != null
                && now.isBefore(order.getCreatedAt().plus(LATE_PAYMENTS));
        order.setPaymentCheckAt(mayStillBePaid ? now.plus(Duration.ofHours(1)) : null);
    }

    /** After a failed step. */
    public void postpone(Long orderId) {
        orderRepository.findForUpdate(orderId)
                .ifPresent(order -> order.setPaymentCheckAt(Instant.now().plus(Duration.ofMinutes(10))));
    }

    /** Looks for a payment and acts on it. Does nothing if there is none, or if one was already found. */
    private void settle(CustomerOrder order) {
        if (order.getRazorpayOrderId() == null || !PaymentStatus.UNPAID.equals(order.getPaymentStatus())) {
            return;
        }
        List<Payment> payments = razorpay.payments(order.getRazorpayOrderId());
        Optional<Payment> paid = find(payments, "captured", order);
        if (OrderStatus.AWAITING_PAYMENT.equals(order.getStatus())) {
            paid.or(() -> find(payments, "authorized", order).map(p -> razorpay.capture(p.id(), p.amount())))
                    .filter(p -> "captured".equals(p.status()))
                    .ifPresent(p -> {
                        order.setRazorpayPaymentId(p.id());
                        order.setPaymentStatus(PaymentStatus.PAID);
                        order.setPaymentCheckAt(null);
                        order.setStatus(OrderStatus.PLACED);
                        announcer.announce(News.PLACED, order);
                    });
        } else {
            // Cancelled, and the items may be sold by now. Money that is only authorized goes back by itself.
            paid.ifPresent(p -> {
                order.setRazorpayPaymentId(p.id());
                order.setPaymentStatus(PaymentStatus.REFUND_DUE);
                order.setPaymentCheckAt(Instant.now());
                announcer.announce(News.PAID_TOO_LATE, order);
            });
        }
    }

    private static Optional<Payment> find(List<Payment> payments, String status, CustomerOrder order) {
        return payments.stream().filter(p -> status.equals(p.status()) && p.amount() == paise(order)
                && RazorpayClient.CURRENCY.equals(p.currency())).findFirst();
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

    private static long paise(CustomerOrder order) {
        return order.getTotal() * 100L;
    }
}
