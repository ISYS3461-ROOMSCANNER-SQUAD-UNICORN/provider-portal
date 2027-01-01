package com.roomscanner.provider.payment;

/** PayPal gave no clear answer, so we do not know whether the money moved. Safe to ask again. */
public class PaymentUnavailableException extends RuntimeException {
    public PaymentUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
