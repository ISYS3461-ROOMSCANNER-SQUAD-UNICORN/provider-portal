package com.roomscanner.provider.payment;

/** PayPal refused the payout and sent no money. The message is PayPal's reason. */
public class PayoutRefusedException extends RuntimeException {
    public PayoutRefusedException(String reason) {
        super(reason);
    }
}
