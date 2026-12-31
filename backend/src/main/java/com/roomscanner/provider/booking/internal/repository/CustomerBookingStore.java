package com.roomscanner.provider.booking.internal.repository;

import com.roomscanner.provider.booking.CustomerBookings.Money;
import com.roomscanner.provider.booking.CustomerBookings.Snapshot;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class CustomerBookingStore {
    public record Position(Instant createdAt, String id) {}

    // CP history includes archived bookings. Pick the last payout attempt independently
    // of reservation status, and never join payouts for a rejected quote.
    private static final String SELECT = """
            SELECT b.id, b.quote_id, b.customer_id, b.provider_id, b.provider_name, b.branch_id,
                   b.branch_name, b.branch_address, b.room_id, b.room_name, b.check_in, b.check_out,
                   b.room_quantity, b.adults, b.children, b.total_paid, b.discount_amount,
                   b.customer_email, b.customer_phone, b.customer_country, b.payment_reference,
                   b.payer_order_id, b.status, b.cancelled_by, b.created_at, b.updated_at, b.version,
                   q.membership_tier, q.discount_package_id, p.id AS payout_id,
                   p.status AS payout_status, p.failure_cause
              FROM booking.booking b
              JOIN booking.price_quote q ON q.id = b.quote_id
              LEFT JOIN LATERAL (
                  SELECT id, status, failure_cause FROM booking.return_payout
                  WHERE booking_id = b.id AND payment_reference = b.payment_reference
                  ORDER BY attempt_no DESC LIMIT 1
              ) p ON true
             WHERE true
            """;

    public Optional<Snapshot> find(JdbcTemplate db, String customer, String id) {
        return db.query(SELECT + " AND b.customer_id = ? AND b.id = ?", this::snapshot, customer, id).stream().findFirst();
    }

    /** Locks the customer's booking so two cancels wait for each other. False when it isn't theirs. */
    public boolean lock(JdbcTemplate db, String customer, String id) {
        return !db.queryForList("SELECT id FROM booking.booking WHERE customer_id = ? AND id = ? FOR UPDATE",
                String.class, customer, id).isEmpty();
    }

    /** Fingerprint of the cancel already saved under this request ID, for any booking in this database. */
    public Optional<String> cancelRequestHash(JdbcTemplate db, String requestId) {
        return db.queryForList("SELECT cancel_request_hash FROM booking.booking WHERE cancel_request_id = ?",
                String.class, requestId).stream().findFirst();
    }

    public void saveCancelRequest(JdbcTemplate db, String id, String requestId, String hash, String reason) {
        db.update("UPDATE booking.booking SET cancel_request_id = ?, cancel_request_hash = ?, cancel_reason = ? WHERE id = ?",
                requestId, hash, reason, id);
    }

    public Optional<Snapshot> forProvider(JdbcTemplate db, UUID provider, String id) {
        return db.query(SELECT + " AND b.provider_id = ? AND b.id = ?", this::snapshot, provider, id)
                .stream().findFirst();
    }

    public Optional<Position> position(JdbcTemplate db, String customer, String id, UUID provider) {
        return db.query("""
                SELECT created_at FROM booking.booking WHERE customer_id = ? AND id = ?
                  AND (?::uuid IS NULL OR provider_id = ?)
                """, (rs, row) -> new Position(rs.getTimestamp("created_at").toInstant(), id),
                customer, id, provider, provider).stream().findFirst();
    }

    public List<Snapshot> page(JdbcTemplate db, String customer, UUID provider, Position after, int limit) {
        var sql = new StringBuilder(SELECT + " AND b.customer_id = ?");
        var args = new ArrayList<Object>();
        args.add(customer);
        if (provider != null) {
            sql.append(" AND b.provider_id = ?");
            args.add(provider);
        }
        if (after != null) {
            sql.append(" AND (b.created_at, b.id COLLATE \"C\") < (?, ?)");
            args.add(Timestamp.from(after.createdAt()));
            args.add(after.id());
        }
        sql.append(" ORDER BY b.created_at DESC, b.id COLLATE \"C\" DESC LIMIT ?");
        args.add((long) limit + 1);
        return db.query(sql.toString(), this::snapshot, args.toArray());
    }

    private Snapshot snapshot(ResultSet rs, int row) throws SQLException {
        String id = rs.getString("id");
        String status = rs.getString("status");
        return new Snapshot(id, rs.getString("quote_id"), rs.getString("customer_id"),
                rs.getObject("provider_id", UUID.class), rs.getString("provider_name"),
                rs.getObject("branch_id", UUID.class), rs.getString("branch_name"), rs.getString("branch_address"),
                id.substring(0, 2), rs.getObject("room_id", UUID.class), rs.getString("room_name"),
                rs.getObject("check_in", LocalDate.class), rs.getObject("check_out", LocalDate.class),
                rs.getInt("room_quantity"), rs.getInt("adults"), rs.getInt("children"), rs.getString("membership_tier"),
                Money.usd(rs.getInt("total_paid")), Money.usd(rs.getInt("discount_amount")),
                rs.getObject("discount_package_id", UUID.class), rs.getString("customer_email"),
                rs.getString("customer_phone"), rs.getString("customer_country"), rs.getString("payment_reference"),
                rs.getString("payer_order_id"), "PENDING".equals(status) ? "PENDING_RECEPTIONIST" : status,
                "CAPTURED", rs.getString("cancelled_by"), rs.getString("payout_status"), rs.getString("payout_id"),
                rs.getString("failure_cause"), rs.getTimestamp("created_at").toInstant(),
                rs.getTimestamp("updated_at").toInstant(), rs.getInt("version"));
    }
}
