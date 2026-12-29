package com.shrunity.Itfirm.entity;

import java.util.List;
import java.util.Map;

/** The statuses an order can have, as stored and as shown to people, and which can follow which. */
public final class OrderStatus {

    /** Waiting for an online payment. It becomes Placed once paid, or Cancelled if that takes too long. */
    public static final String AWAITING_PAYMENT = "Awaiting payment";
    public static final String PLACED = "Placed";
    public static final String SHIPPED = "Shipped";
    public static final String DELIVERED = "Delivered";
    public static final String CANCELLED = "Cancelled";

    // A shipped order can still be cancelled by an admin, for example when the customer refuses the parcel
    private static final Map<String, List<String>> NEXT = Map.of(
            AWAITING_PAYMENT, List.of(), // not for admins to change
            PLACED, List.of(SHIPPED, CANCELLED),
            SHIPPED, List.of(DELIVERED, CANCELLED),
            DELIVERED, List.of(),
            CANCELLED, List.of());

    private OrderStatus() {
    }

    public static boolean cancellableByCustomer(String status) {
        return PLACED.equals(status) || AWAITING_PAYMENT.equals(status);
    }

    public static List<String> next(String status) {
        return NEXT.getOrDefault(status, List.of());
    }
}
