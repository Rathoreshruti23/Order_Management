package com.shrunity.Itfirm.exception;

/** Luna's AI can't answer now. The storefront then uses its own simple suggestions. */
public class StylistUnavailableException extends RuntimeException {
    public StylistUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
