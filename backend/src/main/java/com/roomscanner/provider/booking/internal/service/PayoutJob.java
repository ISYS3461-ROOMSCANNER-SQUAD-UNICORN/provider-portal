package com.roomscanner.provider.booking.internal.service;

import com.roomscanner.provider.booking.CustomerBookings.Detail;
import com.roomscanner.provider.booking.internal.repository.BookingDatabase;
import com.roomscanner.provider.booking.internal.repository.BookingShardRouter;
import com.roomscanner.provider.booking.internal.repository.BookingStore;
import com.roomscanner.provider.booking.internal.repository.CustomerBookingStore;
import com.roomscanner.provider.payment.PaymentUnavailableException;
import com.roomscanner.provider.payment.PayoutRefusedException;
import com.roomscanner.provider.payment.PayoutSender;
import com.roomscanner.provider.payment.PayoutSender.Payout;
import com.roomscanner.provider.payment.PayoutSender.Result;
import com.roomscanner.provider.payment.PayoutSender.Status;
import com.roomscanner.provider.property.BranchLocations;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Sends saved refunds through PayPal and asks about each one until it succeeds or fails (D05).
 * PayPal pays a payout ID only once, so sending again after a crash is safe.
 */
@Component
class PayoutJob {
    private static final Logger log = LoggerFactory.getLogger(PayoutJob.class);
    // 10 per country. Worst case 2 x 10 x 26 s of PayPal calls = 520 s, inside the 10 min lock.
    private static final int BATCH_SIZE = 10;

    private final BookingShardRouter router;
    private final PayoutSender paypal;
    private final CustomerBookingStore bookings;
    private final BookingStore payouts;
    private final BookingChanges changes;
    private final BranchLocations locations;

    PayoutJob(BookingShardRouter router, PayoutSender paypal, CustomerBookingStore bookings, BookingStore payouts,
            BookingChanges changes, BranchLocations locations) {
        this.router = router;
        this.paypal = paypal;
        this.bookings = bookings;
        this.payouts = payouts;
        this.changes = changes;
        this.locations = locations;
    }

    @Scheduled(initialDelayString = "${app.payouts.poll-ms:30000}", fixedDelayString = "${app.payouts.poll-ms:30000}")
    @SchedulerLock(name = "return-payouts", lockAtMostFor = "10m")
    void run() {
        for (BookingDatabase database : router.all()) {
            try {
                stopSendingOld(database);
                for (Pending payout : takePending(database)) {
                    if (Thread.currentThread().isInterrupted()) return; // shutting down
                    try {
                        if (payout.batchId() == null) send(database, payout);
                        else check(database, payout);
                    } catch (PaymentUnavailableException e) {
                        log.warn("Refund {} is still pending; trying again next run. {}: {}",
                                payout.id(), e.getMessage(), e.getCause().getMessage());
                    } catch (RuntimeException e) {
                        log.warn("Refund {} could not be updated; trying again next run", payout.id(), e);
                    }
                }
            } catch (RuntimeException e) {
                log.warn("Refunds in one database could not be handled; trying again next run", e);
            }
        }
    }

    /** PayPal forgets payout IDs after 30 days. Past that, sending again could pay twice, so a person must look. */
    private void stopSendingOld(BookingDatabase database) {
        database.write(db -> db.queryForList("""
                UPDATE booking.return_payout SET sent_at = now()
                WHERE status = 'PENDING' AND sent_at IS NULL AND created_at < now() - INTERVAL '25 days'
                RETURNING id
                """, String.class)).forEach(id -> log.error("Refund {} was not sent in 25 days. Check it in PayPal by hand", id));
    }

    /** Least recently tried first, so refunds that stay stuck never block the others. */
    private List<Pending> takePending(BookingDatabase database) {
        return database.write(db -> db.query("""
                UPDATE booking.return_payout p SET updated_at = clock_timestamp()
                FROM booking.price_quote q
                WHERE q.id = p.quote_id AND p.id = ANY(ARRAY(
                    SELECT id FROM booking.return_payout
                    WHERE status = 'PENDING' AND (sent_at IS NULL OR paypal_batch_id IS NOT NULL)
                    ORDER BY updated_at LIMIT ?))
                RETURNING p.id, p.booking_id, p.paypal_batch_id, p.payer_paypal_account_id, p.amount, p.currency,
                    q.provider_id, q.branch_id
                """, (row, n) -> new Pending(row.getString("id"), row.getString("booking_id"),
                row.getString("paypal_batch_id"), row.getString("payer_paypal_account_id"), row.getInt("amount"),
                row.getString("currency"), row.getObject("provider_id", UUID.class),
                row.getObject("branch_id", UUID.class)), BATCH_SIZE));
    }

    private void send(BookingDatabase database, Pending payout) {
        String batchId;
        try {
            batchId = paypal.send(payout.provider(),
                    new Payout(payout.id(), payout.payerAccount(), payout.cents(), payout.currency())).orElse(null);
        } catch (PayoutRefusedException refused) {
            finish(database, payout, new Result(Status.FAILED, refused.getMessage()));
            return;
        }
        if (batchId == null) log.error("PayPal already has refund {} but gave no batch ID. Check it in PayPal by hand", payout.id());
        // Still PENDING, so the version stays the same and CP gets no notice.
        database.write(db -> db.update("""
                UPDATE booking.return_payout SET paypal_batch_id = ?, sent_at = now() WHERE id = ? AND sent_at IS NULL
                """, batchId, payout.id()));
    }

    private void check(BookingDatabase database, Pending payout) {
        Result result = paypal.check(payout.provider(), payout.batchId());
        if (result.status() != Status.PENDING) finish(database, payout, result);
    }

    /** The result, the new version and CP's notice are saved together, and only once. */
    private void finish(BookingDatabase database, Pending payout, Result result) {
        var location = locations.findAll(Set.of(payout.branch())).get(payout.branch());
        database.write(db -> {
            int saved = db.update("""
                    UPDATE booking.return_payout
                    SET status = ?, failure_cause = ?, version = version + 1, updated_at = now()
                    WHERE id = ? AND status = 'PENDING'
                    """, result.status().name(), result.failureCause(), payout.id());
            if (saved == 0) return null;
            if (payout.bookingId() == null) {
                payouts.saveReturnPayoutNotice(db, payout.id());
            } else {
                var booking = bookings.forProvider(db, payout.provider(), payout.bookingId()).orElseThrow();
                changes.refundFinished(db, new Detail(booking, location.city(), location.timeZone()));
            }
            return null;
        });
    }

    private record Pending(String id, String bookingId, String batchId, String payerAccount, int cents,
            String currency, UUID provider, UUID branch) {}
}
