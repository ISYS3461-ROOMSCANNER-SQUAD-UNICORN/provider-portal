package com.roomscanner.provider.payment;

import java.util.Optional;
import java.util.UUID;

/** C5.4: pays customers back from the hotel's own PayPal account. */
public interface PayoutSender {
    /**
     * Returns PayPal's batch ID. Safe to repeat with the same payout ID: PayPal pays it only once.
     * Empty means PayPal already has this payout but did not say under which batch ID.
     *
     * @throws PayoutRefusedException PayPal clearly said no, so no money was sent
     * @throws PaymentUnavailableException we don't know what happened; try again later
     */
    Optional<String> send(UUID providerId, Payout payout);

    /** @throws PaymentUnavailableException PayPal could not tell us now; ask again later */
    Result check(UUID providerId, String batchId);

    record Payout(String id, String payerAccountId, int cents, String currency) {}

    enum Status { PENDING, SUCCEEDED, FAILED }

    /** failureCause is set only when the payout failed. */
    record Result(Status status, String failureCause) {}
}
