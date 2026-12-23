package com.roomscanner.provider.booking.internal.repository;

import com.roomscanner.provider.booking.QuoteApi.*;
import com.roomscanner.provider.property.QuoteInventory.Listing;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class QuoteStore {
    public void lock(JdbcTemplate db, UUID room) {
        // Same transaction-scoped key as BOOK-01 and the room mutation path.
        db.queryForObject("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", Object.class, room.toString());
    }

    public boolean fits(JdbcTemplate db, Request r, int quantity) {
        // Only the peak simultaneous occupancy matters. An end and start on the
        // same date cancel before the running total, since checkout is exclusive.
        return Boolean.TRUE.equals(db.queryForObject("""
                WITH target AS (SELECT ?::uuid AS room, ?::date AS arrival, ?::date AS departure),
                stays AS (
                    SELECT greatest(check_in, arrival) AS start_day, check_out, room_quantity
                    FROM booking.booking, target
                    WHERE room_id = room AND status IN ('PENDING','CONFIRMED')
                      AND check_in < departure AND check_out > arrival
                    UNION ALL
                    SELECT greatest(check_in, arrival), check_out, room_quantity
                    FROM booking.price_quote, target
                    WHERE room_id = room AND consumed_at IS NULL AND expires_at > statement_timestamp()
                      AND customer_id <> ? AND check_in < departure AND check_out > arrival
                ), changes AS (
                    SELECT start_day AS day, room_quantity AS delta FROM stays
                    UNION ALL SELECT check_out, -room_quantity FROM stays
                ), loads AS (SELECT sum(delta) OVER (ORDER BY day) AS used FROM changes)
                SELECT coalesce(max(used), 0) + ? <= ? FROM loads
                """, Boolean.class, r.roomId(), r.checkIn(), r.checkOut(), r.customerId(), r.roomQuantity(), quantity));
    }

    public Instant replace(JdbcTemplate db, Request r, Listing room, String id, int subtotal, int discount) {
        db.update("""
                UPDATE booking.price_quote SET expires_at = statement_timestamp()
                WHERE room_id = ? AND customer_id = ? AND consumed_at IS NULL AND expires_at > statement_timestamp()
                """, r.roomId(), r.customerId());
        return db.queryForObject("""
                INSERT INTO booking.price_quote (id, customer_id, membership_tier, provider_id, branch_id,
                    room_id, check_in, check_out, room_quantity, adults, children, nightly_price, subtotal,
                    discount_amount, total, currency, created_at, expires_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'USD',
                        statement_timestamp(), statement_timestamp() + interval '15 minutes')
                RETURNING expires_at
                """, Timestamp.class, id, r.customerId(), r.membershipTier().name(), room.provider(), room.branch(),
                r.roomId(), r.checkIn(), r.checkOut(), r.roomQuantity(), r.adults(), r.children(), room.nightlyCents(),
                subtotal, discount, subtotal - discount).toInstant();
    }

    public Quote revalidate(JdbcTemplate db, Request r, String merchant) {
        return db.query("""
                SELECT *, expires_at <= clock_timestamp() AS expired, check_out - check_in AS nights
                FROM booking.price_quote WHERE id = ? AND room_id = ? AND customer_id = ?
                  AND membership_tier = ? AND check_in = ? AND check_out = ?
                  AND room_quantity = ? AND adults = ? AND children = ? AND consumed_at IS NULL
                """, (rs, row) -> {
            if (rs.getBoolean("expired")) {
                throw new Rejected(422, "QUOTE_EXPIRED", "Request a new quote before paying.");
            }
            return new Quote(r.quoteId(), rs.getTimestamp("expires_at").toInstant(), rs.getInt("nights"),
                    Money.usd(rs.getInt("subtotal")), Money.usd(rs.getInt("discount_amount")),
                    Money.usd(rs.getInt("total")), rs.getObject("discount_package_id", UUID.class), merchant);
        }, r.quoteId(), r.roomId(), r.customerId(), r.membershipTier().name(), r.checkIn(), r.checkOut(),
                r.roomQuantity(), r.adults(), r.children()).stream().findFirst().orElseThrow(() ->
                new Rejected(422, "QUOTE_MISMATCH", "The supplied details do not match an unused quote."));
    }
}
