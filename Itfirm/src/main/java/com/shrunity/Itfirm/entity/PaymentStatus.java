package com.shrunity.Itfirm.entity;

/** Where the money for an online order is. Orders paid in cash on delivery have none of these. */
public final class PaymentStatus {

    public static final String UNPAID = "Unpaid";
    public static final String PAID = "Paid";
    public static final String REFUND_DUE = "Refund due";
    public static final String REFUNDED = "Refunded";

    private PaymentStatus() {
    }
}
