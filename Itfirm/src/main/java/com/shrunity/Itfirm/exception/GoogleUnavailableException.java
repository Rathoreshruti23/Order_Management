package com.shrunity.Itfirm.exception;

/** We can't check Google sign-ins right now. The details are for the log, not for customers. */
public class GoogleUnavailableException extends RuntimeException {
    public GoogleUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
