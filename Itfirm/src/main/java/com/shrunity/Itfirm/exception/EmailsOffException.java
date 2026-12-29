package com.shrunity.Itfirm.exception;

/** Something needs emails, but no mail server is set up. */
public class EmailsOffException extends RuntimeException {
    public EmailsOffException(String message) {
        super(message);
    }
}
