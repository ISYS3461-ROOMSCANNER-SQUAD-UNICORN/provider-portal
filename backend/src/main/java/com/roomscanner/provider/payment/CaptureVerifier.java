package com.roomscanner.provider.payment;

import java.util.Optional;
import java.util.UUID;

/** C5.2 must verify completed capture, order and merchant with the provider's keys.
 * Empty means invalid. Transport errors must propagate, never authorize a booking. */
public interface CaptureVerifier {
    Optional<Capture> verify(UUID providerId, String paymentReference, String payerOrderId);

    record Capture(String customId, String payerAccountId, int cents, String currency) {}
}
