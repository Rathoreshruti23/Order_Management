package com.shrunity.Itfirm.exception;

/** Razorpay couldn't be reached or refused a call. The details are for the log, not for customers. */
public class PaymentServiceException extends RuntimeException {
    public PaymentServiceException(String message, Throwable cause) {
        super(message, cause);
    }
}
