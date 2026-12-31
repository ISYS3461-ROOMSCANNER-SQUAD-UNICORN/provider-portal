package com.roomscanner.provider.payment;

/** We could not ask PayPal, so we do not know whether the customer paid. CP should send the request again. */
public class PaymentUnavailableException extends RuntimeException {
    public PaymentUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
