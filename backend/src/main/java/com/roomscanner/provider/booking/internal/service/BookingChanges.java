package com.roomscanner.provider.booking.internal.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.roomscanner.provider.booking.CustomerBookings.Detail;
import com.roomscanner.provider.booking.internal.repository.BookingDatabase;
import com.roomscanner.provider.booking.internal.repository.CustomerBookingStore;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Saves an approval, a cancellation with its refund, or a finished refund, and CP's notice.
 * Call inside one write. For confirm and cancel, lock the booking row and check the rules first.
 */
@Component
class BookingChanges {
    private final CustomerBookingStore bookings;
    private final ObjectMapper json;

    BookingChanges(CustomerBookingStore bookings, ObjectMapper json) {
        this.bookings = bookings;
        this.json = json;
    }

    Detail confirm(JdbcTemplate db, Detail before) {
        saveStatus(db, before, "CONFIRMED", null);
        return saveNotice(db, before, "BOOKING_CONFIRMED");
    }

    /** cancelledBy is CUSTOMER or RECEPTIONIST. The full amount goes back (D06). */
    Detail cancel(BookingDatabase shard, JdbcTemplate db, Detail before, String cancelledBy) {
        saveStatus(db, before, "CANCELLED", cancelledBy);
        saveFullRefund(db, before, shard.newId());
        return saveNotice(db, before, "BOOKING_CANCELLED");
    }

    /** Call after saving the refund's result. */
    void refundFinished(JdbcTemplate db, Detail before) {
        db.update("""
                UPDATE booking.booking SET updated_at = statement_timestamp(), version = version + 1 WHERE id = ?
                """, before.booking().bookingId());
        saveNotice(db, before, "PAYOUT_UPDATED");
    }

    private void saveStatus(JdbcTemplate db, Detail before, String status, String cancelledBy) {
        db.update("""
                UPDATE booking.booking SET status = ?, cancelled_by = ?, decided_at = statement_timestamp(),
                    updated_at = statement_timestamp(), version = version + 1 WHERE id = ?
                """, status, cancelledBy, before.booking().bookingId());
    }

    /** Saved as PENDING. No money is sent here. */
    private void saveFullRefund(JdbcTemplate db, Detail before, String refundId) {
        db.update("""
                INSERT INTO booking.return_payout (id, quote_id, booking_id, payment_reference,
                    attempt_no, amount, currency, payer_paypal_account_id)
                SELECT ?, quote_id, id, payment_reference, 1, total_paid, currency, payer_paypal_account_id
                FROM booking.booking WHERE id = ?
                """, refundId, before.booking().bookingId());
    }

    /** Reads the booking again so the notice, and the returned booking, show what was just saved. */
    private Detail saveNotice(JdbcTemplate db, Detail before, String type) {
        String id = before.booking().bookingId();
        var after = new Detail(bookings.forProvider(db, before.booking().providerId(), id).orElseThrow(),
                before.city(), before.propertyTimeZone());
        var event = UUID.randomUUID();
        var payload = json.createObjectNode().put("eventId", event.toString()).put("eventType", type)
                .put("occurredAt", Instant.now().truncatedTo(ChronoUnit.MILLIS).toString()).putNull("returnPayout");
        ObjectNode bookingPayload = json.valueToTree(after);
        bookingPayload.put("createdAt", after.booking().createdAt().truncatedTo(ChronoUnit.MILLIS).toString());
        bookingPayload.put("updatedAt", after.booking().updatedAt().truncatedTo(ChronoUnit.MILLIS).toString());
        payload.set("booking", bookingPayload);
        db.update("""
                INSERT INTO booking.outgoing_message (id, type, booking_id, quote_id, payload)
                VALUES (?, ?, ?, ?, ?::jsonb)
                """, event, type, id, after.booking().quoteId(), payload.toString());
        return after;
    }
}
