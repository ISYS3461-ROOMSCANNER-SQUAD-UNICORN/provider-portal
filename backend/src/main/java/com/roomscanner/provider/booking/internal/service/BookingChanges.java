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
 * Saves an approval or a cancellation, the refund it needs and CP's notice.
 * Call inside one write, with the booking row locked and the rules already checked.
 */
@Component
class BookingChanges {
    private final CustomerBookingStore bookings;
    private final ObjectMapper json;

    BookingChanges(CustomerBookingStore bookings, ObjectMapper json) {
        this.bookings = bookings;
        this.json = json;
    }

    Detail confirm(BookingDatabase shard, JdbcTemplate db, Detail before) {
        return save(shard, db, before, null);
    }

    /** cancelledBy is CUSTOMER or RECEPTIONIST. The full amount goes back (D06). */
    Detail cancel(BookingDatabase shard, JdbcTemplate db, Detail before, String cancelledBy) {
        return save(shard, db, before, cancelledBy);
    }

    private Detail save(BookingDatabase shard, JdbcTemplate db, Detail before, String cancelledBy) {
        boolean cancel = cancelledBy != null;
        var booking = before.booking();
        String id = booking.bookingId();
        db.update("""
                UPDATE booking.booking SET status = ?, cancelled_by = ?, decided_at = statement_timestamp(),
                    updated_at = statement_timestamp(), version = version + 1 WHERE id = ?
                """, cancel ? "CANCELLED" : "CONFIRMED", cancelledBy, id);
        if (cancel) {
            db.update("""
                    INSERT INTO booking.return_payout (id, quote_id, booking_id, payment_reference,
                        attempt_no, amount, currency, payer_paypal_account_id)
                    SELECT ?, quote_id, id, payment_reference, 1, total_paid, currency, payer_paypal_account_id
                    FROM booking.booking WHERE id = ?
                    """, shard.newId(), id);
        }
        var after = new Detail(bookings.forProvider(db, booking.providerId(), id).orElseThrow(),
                before.city(), before.propertyTimeZone());
        var event = UUID.randomUUID();
        String type = cancel ? "BOOKING_CANCELLED" : "BOOKING_CONFIRMED";
        var payload = json.createObjectNode().put("eventId", event.toString()).put("eventType", type)
                .put("occurredAt", Instant.now().truncatedTo(ChronoUnit.MILLIS).toString()).putNull("returnPayout");
        ObjectNode bookingPayload = json.valueToTree(after);
        bookingPayload.put("createdAt", after.booking().createdAt().truncatedTo(ChronoUnit.MILLIS).toString());
        bookingPayload.put("updatedAt", after.booking().updatedAt().truncatedTo(ChronoUnit.MILLIS).toString());
        payload.set("booking", bookingPayload);
        db.update("""
                INSERT INTO booking.outgoing_message (id, type, booking_id, quote_id, payload)
                VALUES (?, ?, ?, ?, ?::jsonb)
                """, event, type, id, booking.quoteId(), payload.toString());
        return after;
    }
}
