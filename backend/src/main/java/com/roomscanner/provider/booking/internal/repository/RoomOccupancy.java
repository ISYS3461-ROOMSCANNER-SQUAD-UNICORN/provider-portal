package com.roomscanner.provider.booking.internal.repository;

import java.time.LocalDate;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;

final class RoomOccupancy {
    private RoomOccupancy() {}

    static void lock(JdbcTemplate db, UUID room) {
        db.queryForObject("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", Object.class, room.toString());
    }

    // A checkout and another arrival on the same day share no night. Aggregate each
    // day's changes before taking the running total. Null departure covers all future nights.
    static long peak(JdbcTemplate db, UUID room, LocalDate arrival, LocalDate departure, String replacingCustomer) {
        return db.queryForObject("""
                WITH span AS (SELECT ?::uuid AS room, ?::date AS arrival, coalesce(?::date, 'infinity'::date) AS departure),
                stays AS (
                    SELECT greatest(check_in, arrival) AS start_day, check_out, room_quantity
                    FROM booking.booking, span WHERE room_id = room AND status IN ('PENDING','CONFIRMED')
                      AND check_in < departure AND check_out > arrival
                    UNION ALL
                    SELECT greatest(check_in, arrival), check_out, room_quantity
                    FROM booking.price_quote, span WHERE room_id = room AND consumed_at IS NULL
                      AND expires_at > statement_timestamp() AND customer_id IS DISTINCT FROM ?::text
                      AND check_in < departure AND check_out > arrival
                ), changes AS (
                    SELECT start_day AS day, room_quantity AS delta FROM stays
                    UNION ALL SELECT check_out, -room_quantity FROM stays
                ), daily AS (SELECT day, sum(delta) AS delta FROM changes GROUP BY day),
                loads AS (SELECT sum(delta) OVER (ORDER BY day) AS used FROM daily)
                SELECT coalesce(max(used), 0)::bigint FROM loads
                """, Long.class, room, arrival, departure, replacingCustomer);
    }
}
