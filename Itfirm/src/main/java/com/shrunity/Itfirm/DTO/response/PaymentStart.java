package com.shrunity.Itfirm.DTO.response;

/** What the storefront needs to open Razorpay's payment window. checkout is null if nothing is left to pay. */
public record PaymentStart(OrderResponse order, Checkout checkout) {

    /** amount is in paise. keyId is Razorpay's public key, not the secret. */
    public record Checkout(String keyId, String razorpayOrderId, long amount, String currency, long secondsLeft) {
    }
}
