package com.roomscanner.provider.booking.internal.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.roomscanner.provider.booking.CustomerBookings.Detail;
import com.roomscanner.provider.booking.ReceptionistWorkflow;
import com.roomscanner.provider.booking.internal.repository.BookingDatabase;
import com.roomscanner.provider.booking.internal.repository.BookingShardRouter;
import com.roomscanner.provider.booking.internal.repository.CustomerBookingStore;
import com.roomscanner.provider.property.BranchLocations;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
class ReceptionistBookings implements ReceptionistWorkflow {

    private final BookingShardRouter shards;
    private final CustomerBookingStore bookings;
    private final BranchLocations locations;
    private final ObjectMapper json;

    public ReceptionistBookings(BookingShardRouter shards, CustomerBookingStore bookings,
                               BranchLocations locations, ObjectMapper json) {
        this.shards = shards;
        this.bookings = bookings;
        this.locations = locations;
        this.json = json;
    }

    public Detail get(UUID provider, String id) {
        return shard(id).read(db -> detail(db, provider, id));
    }

    public Detail decide(UUID provider, String id, Decision decision) {
        var shard = shard(id);
        return shard.write(db -> {
            lockBooking(db, provider, id);
            var before = detail(db, provider, id);
            boolean decline = decision == Decision.DECLINE;
            String status = decline ? "CANCELLED" : "CONFIRMED";
            var booking = before.booking();
            if (status.equals(booking.bookingStatus())
                    && (!decline || "RECEPTIONIST".equals(booking.cancelledBy()))) return before;
            if (!"PENDING_RECEPTIONIST".equals(booking.bookingStatus())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Booking already decided");
            }
            if (decline && !LocalDate.now(ZoneId.of(before.propertyTimeZone())).isBefore(booking.checkIn())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Check-in date has arrived");
            }
            db.update("""
                    UPDATE booking.booking SET status = ?, cancelled_by = ?, decided_at = statement_timestamp(),
                        updated_at = statement_timestamp(), version = version + 1 WHERE id = ?
                    """, status, decline ? "RECEPTIONIST" : null, id);
            if (decline) {
                db.update("""
                        INSERT INTO booking.return_payout (id, quote_id, booking_id, payment_reference,
                            attempt_no, amount, currency, payer_paypal_account_id)
                        SELECT ?, quote_id, id, payment_reference, 1, total_paid, currency, payer_paypal_account_id
                        FROM booking.booking WHERE id = ?
                        """, shard.newId(), id);
            }
            var after = detail(db, provider, id);
            var event = UUID.randomUUID();
            String type = decline ? "BOOKING_CANCELLED" : "BOOKING_CONFIRMED";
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
        });
    }

    private BookingDatabase shard(String id) {
        try {
            return shards.forId(id);
        } catch (IllegalArgumentException invalid) {
            throw missing();
        }
    }

    private void lockBooking(JdbcTemplate db, UUID provider, String id) {
        if (db.queryForList("SELECT id FROM booking.booking WHERE provider_id = ? AND id = ? FOR UPDATE",
                String.class, provider, id).isEmpty()) throw missing();
    }

    private Detail detail(JdbcTemplate db, UUID provider, String id) {
        var row = bookings.forProvider(db, provider, id).orElseThrow(ReceptionistBookings::missing);
        var location = locations.findAll(Set.of(row.branchId())).get(row.branchId());
        if (location == null) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Branch unavailable");
        return new Detail(row, location.city(), location.timeZone());
    }

    private static ResponseStatusException missing() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found");
    }
}
