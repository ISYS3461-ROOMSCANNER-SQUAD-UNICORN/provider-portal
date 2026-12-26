package com.roomscanner.provider.booking.internal.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.roomscanner.provider.booking.CustomerBookings.Detail;
import com.roomscanner.provider.booking.ReceptionistWorkflow;
import com.roomscanner.provider.booking.internal.repository.BookingDatabase;
import com.roomscanner.provider.booking.internal.repository.BookingShardRouter;
import com.roomscanner.provider.booking.internal.repository.CustomerBookingStore;
import com.roomscanner.provider.property.BranchLocations;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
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

    public enum Tab { WAITING, APPROVED, CANCELLED, PAST, ARCHIVED }

    public record Row(String id, UUID branch, String branchName, String roomName, String guest,
                      LocalDate checkIn, LocalDate checkOut, int rooms, int adults, int children,
                      int paidCents, String status, boolean archived, Instant createdAt) {}
    public record Entry(Row booking, Tab tab) {}

    public List<Entry> list(UUID provider) {
        var rows = new ArrayList<Row>();
        for (String country : List.of("US", "CA")) {
            rows.addAll(shards.forBranchCountry(country).read(db -> db.query("""
                    SELECT id, branch_id, branch_name, room_name, customer_email, check_in, check_out,
                        room_quantity, adults, children, total_paid, status, workflow_archived_at, created_at
                    FROM booking.booking WHERE provider_id = ?
                    """, (rs, i) -> new Row(rs.getString("id"), rs.getObject("branch_id", UUID.class),
                    rs.getString("branch_name"), rs.getString("room_name"), rs.getString("customer_email"),
                    rs.getObject("check_in", LocalDate.class), rs.getObject("check_out", LocalDate.class),
                    rs.getInt("room_quantity"), rs.getInt("adults"), rs.getInt("children"), rs.getInt("total_paid"),
                    rs.getString("status"), rs.getTimestamp("workflow_archived_at") != null,
                    rs.getTimestamp("created_at").toInstant()), provider)));
        }
        var branches = rows.stream().map(Row::branch).collect(Collectors.toSet());
        var localities = locations.findAll(branches);
        var now = Instant.now();
        return rows.stream().sorted(Comparator.comparing(Row::createdAt).thenComparing(Row::id).reversed())
                .map(row -> new Entry(row, tab(row, localities, now))).toList();
    }

    private Tab tab(Row row, Map<UUID, BranchLocations.Location> localities, Instant now) {
        if (row.archived()) return Tab.ARCHIVED;
        if ("PENDING".equals(row.status())) return Tab.WAITING;
        if ("CANCELLED".equals(row.status())) return Tab.CANCELLED;
        var location = localities.get(row.branch());
        if (location == null) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Branch unavailable");
        return row.checkOut().isBefore(LocalDate.ofInstant(now, ZoneId.of(location.timeZone()))) ? Tab.PAST : Tab.APPROVED;
    }

    public void archive(UUID provider, String id) {
        shard(id).write(db -> {
            lockBooking(db, provider, id);
            var entry = detail(db, provider, id);
            var row = entry.booking();
            boolean completed = "CONFIRMED".equals(row.bookingStatus()) &&
                    row.checkOut().isBefore(LocalDate.now(ZoneId.of(entry.propertyTimeZone())));
            if (!completed && !"CANCELLED".equals(row.bookingStatus())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Only finished bookings can be archived");
            }
            db.update("""
                    UPDATE booking.booking SET workflow_archived_at = statement_timestamp()
                    WHERE id = ? AND workflow_archived_at IS NULL
                    """, id);
            return null;
        });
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
                    .put("occurredAt", Instant.now().toString()).putNull("returnPayout");
            payload.set("booking", json.valueToTree(after));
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
