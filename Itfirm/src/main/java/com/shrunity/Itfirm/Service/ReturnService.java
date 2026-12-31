package com.shrunity.Itfirm.Service;

import com.shrunity.Itfirm.DTO.request.ReturnRequest;
import com.shrunity.Itfirm.DTO.request.ReturnStatusRequest;
import com.shrunity.Itfirm.DTO.response.AdminOrderResponse;
import com.shrunity.Itfirm.DTO.response.OrderResponse;
import com.shrunity.Itfirm.Service.OrderEmails.News;
import com.shrunity.Itfirm.entity.CustomerOrder;
import com.shrunity.Itfirm.entity.OrderItem;
import com.shrunity.Itfirm.entity.OrderReturn;
import com.shrunity.Itfirm.entity.User;
import com.shrunity.Itfirm.exception.InvalidOrderException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional
public class ReturnService {

    private final OrderService orderService;
    private final StockService stockService;
    private final OrderAnnouncer announcer;

    /** The customer asks to send items of their own order back. */
    public OrderResponse request(User user, Long orderId, ReturnRequest request) {
        CustomerOrder order = orderService.findOwnForUpdate(user, orderId);
        if (order.getOrderReturn() != null) {
            throw new InvalidOrderException("You've already asked for a return of this order.");
        }
        if (order.returnBefore() == null) {
            throw new InvalidOrderException("This order can't be returned. Returns are possible for 7 days after delivery.");
        }
        int refund = 0;
        for (ReturnRequest.Line line : request.items()) {
            OrderItem item = line.line() < order.getItems().size() ? order.getItems().get(line.line()) : null;
            if (item == null || item.getReturnQuantity() != null || line.quantity() > item.getQuantity()) {
                throw new InvalidOrderException("Those items don't match your order. Reload the page and try again.");
            }
            item.setReturnQuantity(line.quantity());
            refund += item.getPrice() * line.quantity();
        }
        OrderReturn orderReturn = new OrderReturn();
        orderReturn.setStatus(OrderReturn.REQUESTED);
        orderReturn.setRequestedAt(Instant.now());
        orderReturn.setReason(request.reason());
        orderReturn.setDetails(request.details() == null || request.details().isBlank() ? null : request.details().trim());
        orderReturn.setRefund(order.paidFor(refund));
        if (!order.isPaidOnline()) {
            orderReturn.setUpiId(checkedUpiId(request.upiId()));
        }
        order.setOrderReturn(orderReturn);
        return OrderResponse.from(order);
    }

    /** The customer corrects where the refund of an order paid in cash goes. */
    public OrderResponse changeUpiId(User user, Long orderId, String upiId) {
        CustomerOrder order = orderService.findOwnForUpdate(user, orderId);
        OrderReturn orderReturn = order.getOrderReturn();
        if (orderReturn == null || order.isPaidOnline() || !OrderReturn.OPEN.contains(orderReturn.getStatus())) {
            throw new InvalidOrderException("The UPI ID can't be changed any more.");
        }
        orderReturn.setUpiId(checkedUpiId(upiId));
        return OrderResponse.from(order);
    }

    private static String checkedUpiId(String typed) {
        String upiId = typed == null ? "" : typed.trim();
        if (upiId.length() > 100 || !upiId.matches("[A-Za-z0-9._-]{2,}@[A-Za-z][A-Za-z0-9]+")) {
            throw new InvalidOrderException("Enter the UPI ID to send your refund to, like name@bank.");
        }
        return upiId;
    }

    /** For admins. */
    public AdminOrderResponse updateStatus(Long orderId, ReturnStatusRequest request) {
        CustomerOrder order = orderService.findForUpdate(orderId);
        OrderReturn orderReturn = order.getOrderReturn();
        String status = request.status();
        if (orderReturn == null || !orderReturn.next(order.isPaidOnline()).contains(status)) {
            throw new InvalidOrderException("This return can't be changed to " + status + ". Its status is "
                    + (orderReturn == null ? "not requested" : orderReturn.getStatus()) + ".");
        }
        if (OrderReturn.DECLINED.equals(status)) {
            if (request.note() == null || request.note().isBlank()) {
                throw new InvalidOrderException("Tell the customer why you're declining the return.");
            }
            orderReturn.setNote(request.note().trim());
        }
        if (OrderReturn.REFUNDED.equals(status)) {
            if (!order.isPaidOnline() && !orderReturn.getUpiId().equals(request.upiId())) {
                throw new InvalidOrderException("The customer has changed their UPI ID to " + orderReturn.getUpiId()
                        + ". Check where you sent the money before you mark it as sent.");
            }
            orderReturn.setRefundedByHand(true);
            order.setPaymentCheckAt(null); // so PaymentJob doesn't send it too
        }
        orderReturn.setStatus(status);
        if (OrderReturn.REFUND_DUE.equals(status)) {
            orderReturn.setReceivedAt(Instant.now());
            if (request.restock()) {
                stockService.putBack(returned(order));
            }
            if (order.isPaidOnline()) {
                order.setPaymentCheckAt(Instant.now()); // PaymentJob sends the refund
            }
        }
        announcer.announce(switch (status) {
            case OrderReturn.APPROVED -> News.RETURN_APPROVED;
            case OrderReturn.DECLINED -> News.RETURN_DECLINED;
            case OrderReturn.REFUND_DUE -> News.RETURN_RECEIVED;
            default -> News.RETURN_REFUNDED;
        }, order);
        return AdminOrderResponse.from(order);
    }

    /** Copies of the returned items, with only the pieces that came back. */
    private static List<OrderItem> returned(CustomerOrder order) {
        return order.getItems().stream().filter(i -> i.getReturnQuantity() != null)
                .map(i -> new OrderItem(i.getProductId(), i.getName(), i.getImage(), i.getSize(), i.getColor(),
                        i.getReturnQuantity(), i.getPrice(), i.getStockTaken(), null)).toList();
    }
}
