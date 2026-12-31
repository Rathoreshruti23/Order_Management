package com.shrunity.Itfirm.Service;

import com.shrunity.Itfirm.DTO.response.OrderResponse;
import com.shrunity.Itfirm.entity.OrderItem;
import com.shrunity.Itfirm.entity.ShippingAddress;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.stream.Collectors;

/** Tells customers by email what is happening with their order. */
@Component
@RequiredArgsConstructor
public class OrderEmails {

    public enum News { PLACED, SHIPPED, CANCELLED_BY_CUSTOMER, CANCELLED_BY_SHOP, PAID_TOO_LATE,
        RETURN_APPROVED, RETURN_DECLINED, RETURN_RECEIVED, RETURN_REFUNDED }

    /** Published when an order changes; order is a copy made at that moment. */
    public record OrderChanged(News news, String email, OrderResponse order) {
    }

    private final Mailer mailer;

    // Only once the change is saved, and in the background, so email trouble never affects the order
    @Async
    @TransactionalEventListener
    public void send(OrderChanged event) {
        OrderResponse order = event.order();
        String number = "#" + order.id();
        switch (event.news()) {
            case PLACED -> send(event, "We've got your order " + number, """
                    Thank you for your order. We'll email you again when it ships.

                    %s

                    Changed your mind? You can cancel until it ships:""".formatted(details(order)));
            case SHIPPED -> send(event, "Your order " + number + " is on its way", """
                    Good news: your order %s has shipped.%s

                    %s

                    See your orders:""".formatted(number, cash(order)
                            ? " Please have " + rupees(order.total()) + " ready to pay on delivery." : "", details(order)));
            case CANCELLED_BY_CUSTOMER -> send(event, "Your order " + number + " is cancelled", """
                    We've cancelled your order %s, as you asked.%s

                    See your orders:""".formatted(number, moneyAfterCancelling(order)));
            case CANCELLED_BY_SHOP -> send(event, "Your order " + number + " is cancelled", """
                    We're sorry, your order %s has been cancelled.%s

                    See your orders:""".formatted(number, moneyAfterCancelling(order)));
            case PAID_TOO_LATE -> send(event, "We're refunding your payment for order " + number, """
                    Your payment for order %s reached us after the order was cancelled, so we won't send it.%s

                    See your orders:""".formatted(number, moneyAfterCancelling(order)));
            case RETURN_APPROVED -> send(event, "Your return for order " + number + " is approved", """
                    You can send these items of order %s back:

                    %s

                    Please pack them unused, with their tags. We'll contact you about getting them back to us. Once they \
                    arrive, we'll refund %s.

                    See your orders:""".formatted(number, returnedItems(order), rupees(order.orderReturn().refund())));
            case RETURN_DECLINED -> send(event, "About your return for order " + number, """
                    We're sorry, we can't accept your return for order %s. Our reason:

                    %s

                    See your orders:""".formatted(number, order.orderReturn().note()));
            case RETURN_RECEIVED -> send(event, "We've received your return for order " + number, """
                    Your returned items of order %s have arrived. We'll refund %s to %s

                    See your orders:""".formatted(number, rupees(order.orderReturn().refund()), cash(order)
                            ? "your UPI ID, and email you when it's sent."
                            : "the way you paid. That usually takes 5 to 7 working days."));
            case RETURN_REFUNDED -> send(event, "We've sent your refund for order " + number, """
                    We've sent %s%s for the items you returned from order %s.

                    See your orders:""".formatted(rupees(order.orderReturn().refund()),
                            cash(order) ? " to " + order.orderReturn().upiId() : "", number));
        }
    }

    private void send(OrderChanged event, String subject, String text) {
        mailer.send(event.email(), subject, "Hello " + event.order().shippingAddress().getFullName() + ",\n\n"
                + text + "\n" + mailer.link("/orders") + "\n\nShrunity\n");
    }

    private static String details(OrderResponse order) {
        String items = order.items().stream().map(OrderEmails::line).collect(Collectors.joining("\n"));
        ShippingAddress a = order.shippingAddress();
        return """
                Order #%d
                %s
                %sShipping: %s
                Total: %s%s

                Deliver to:
                %s
                %s
                %s, %s %s""".formatted(order.id(), items,
                order.couponCode() == null ? "" : "Coupon " + order.couponCode() + ": -" + rupees(order.discount()) + "\n",
                order.shippingFee() == 0 ? "free" : rupees(order.shippingFee()),
                rupees(order.total()), cash(order) ? " (cash on delivery)" : " (paid online)",
                a.getFullName(), a.getLine1(), a.getCity(), a.getState(), a.getPincode());
    }

    private static String line(OrderItem item) {
        return "- " + item.getQuantity() + " x " + item.getName() + ", size " + item.getSize() + ", "
                + item.getColor() + ": " + rupees(item.getPrice() * item.getQuantity());
    }

    private static String returnedItems(OrderResponse order) {
        return order.items().stream().filter(i -> i.getReturnQuantity() != null).map(i -> "- " + i.getReturnQuantity()
                + " x " + i.getName() + ", size " + i.getSize() + ", " + i.getColor()).collect(Collectors.joining("\n"));
    }

    private static boolean cash(OrderResponse order) {
        return "COD".equals(order.paymentMethod());
    }

    private static String moneyAfterCancelling(OrderResponse order) {
        return cash(order) ? " You don't need to pay anything."
                : " We'll refund your payment to the way you paid. That usually takes 5 to 7 working days.";
    }

    // Grouped the Indian way, like the storefront: 1,00,000
    static String rupees(int amount) {
        return "\u20B9" + String.valueOf(amount).replaceAll("(\\d)(?=(\\d\\d)+\\d$)", "$1,");
    }
}
