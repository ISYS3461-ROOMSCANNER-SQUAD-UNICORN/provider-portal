package com.roomscanner.provider.booking.internal.repository;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.roomscanner.provider.booking.BookFromCp.Reply;
import com.roomscanner.provider.booking.BookFromCp.Request;
import com.roomscanner.provider.payment.CaptureVerifier.Capture;
import com.roomscanner.provider.property.BookingInventory.Room;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class BookingStore {
    private final ObjectMapper json;

    public BookingStore(ObjectMapper json) {
        this.json = json;
    }

    public record Quote(UUID provider, UUID branch, UUID room, int total, boolean used, ObjectNode details) {}

    public Optional<Quote> quote(JdbcTemplate db, String id) {
        return db.query("""
                SELECT * FROM booking.price_quote WHERE id = ?
                """, (rs, row) -> {
            var details = json.createObjectNode()
                    .put("customerId", rs.getString("customer_id"))
                    .put("providerId", rs.getString("provider_id"))
                    .put("branchId", rs.getString("branch_id"))
                    .put("roomId", rs.getString("room_id"))
                    .put("checkIn", rs.getString("check_in"))
                    .put("checkOut", rs.getString("check_out"))
                    .put("roomQuantity", rs.getInt("room_quantity"))
                    .put("adults", rs.getInt("adults"))
                    .put("children", rs.getInt("children"))
                    .put("membershipTier", rs.getString("membership_tier"))
                    .put("discountPolicyId", rs.getString("discount_package_id"));
            details.set("discount", money(rs.getInt("discount_amount"), "USD"));
            return new Quote(rs.getObject("provider_id", UUID.class), rs.getObject("branch_id", UUID.class),
                    rs.getObject("room_id", UUID.class), rs.getInt("total"), rs.getTimestamp("consumed_at") != null, details);
        }, id).stream().findFirst();
    }

    public Optional<Reply> previous(JdbcTemplate db, Request r, String hash) {
        return db.query("""
                SELECT request_id, request_hash, creation_reply, NULL AS reply_code, id, status, NULL AS failure_cause
                FROM booking.booking WHERE request_id = ? OR payment_reference = ?
                UNION ALL
                SELECT request_id, request_hash, NULL, reply_code, id, status, failure_cause
                FROM booking.return_payout WHERE request_id IS NOT NULL AND (request_id = ? OR payment_reference = ?)
                """, (rs, row) -> {
            if (!r.requestId.equals(rs.getString("request_id"))) {
                return Reply.error(409, "PAYMENT_ALREADY_USED", r.requestId);
            }
            if (!hash.equals(rs.getString("request_hash"))) {
                return Reply.error(409, "DUPLICATE_REQUEST_CONFLICT", r.requestId);
            }
            String code = rs.getString("reply_code");
            if (code != null) {
                var reply = Reply.error(code.equals("ROOM_NOT_AVAILABLE") ? 409 : 422, code, r.requestId);
                reply.body().put("returnPayoutReference", rs.getString("id"))
                        .put("returnPayoutStatus", rs.getString("status"));
                if (rs.getString("failure_cause") != null) reply.body().put("failureCause", rs.getString("failure_cause"));
                return reply;
            }
            try {
                return new Reply(200, (ObjectNode) json.readTree(rs.getString("creation_reply")));
            } catch (JsonProcessingException e) {
                throw new IllegalStateException("Invalid stored booking reply", e);
            }
        }, r.requestId, r.paymentReference, r.requestId, r.paymentReference).stream()
                .min(java.util.Comparator.comparing(reply -> "PAYMENT_ALREADY_USED".equals(
                        reply.body().path("code").asText())));
    }

    // Count the peak nightly load, excluding this quote's own hold. Checkout is exclusive.
    public boolean fits(JdbcTemplate db, String quote, int quantity) {
        return Boolean.TRUE.equals(db.queryForObject("""
                WITH target AS (SELECT * FROM booking.price_quote WHERE id = ?),
                stays AS (
                    SELECT b.check_in, b.check_out, b.room_quantity FROM booking.booking b, target t
                    WHERE b.room_id = t.room_id AND b.status IN ('PENDING','CONFIRMED')
                      AND b.check_in < t.check_out AND b.check_out > t.check_in
                    UNION ALL
                    SELECT q.check_in, q.check_out, q.room_quantity FROM booking.price_quote q, target t
                    WHERE q.room_id = t.room_id AND q.id <> t.id AND q.consumed_at IS NULL
                      AND q.expires_at > statement_timestamp()
                      AND q.check_in < t.check_out AND q.check_out > t.check_in
                ), changes AS (
                    SELECT greatest(s.check_in, t.check_in) AS day, s.room_quantity AS delta FROM stays s, target t
                    UNION ALL SELECT check_out, -room_quantity FROM stays
                ), loads AS (SELECT sum(delta) OVER (ORDER BY day) AS used FROM changes)
                SELECT room_quantity + coalesce((SELECT max(used) FROM loads), 0) <= ? FROM target
                """, Boolean.class, quote, quantity));
    }

    public Reply reserve(JdbcTemplate db, Request r, String hash, String id, Quote q, Room room,
                         String residence, Capture payment) {
        var at = db.queryForObject("""
                INSERT INTO booking.booking (id, quote_id, request_id, request_hash, customer_id,
                    customer_email, customer_phone, customer_country, provider_id, branch_id, room_id,
                    provider_name, branch_name, branch_address, room_name, check_in, check_out,
                    room_quantity, adults, children, total_paid, discount_amount, currency,
                    payment_reference, payer_order_id, payer_paypal_account_id)
                SELECT ?, id, ?, ?, customer_id, ?, ?, ?, provider_id, branch_id, room_id,
                    ?, ?, ?, ?, check_in, check_out, room_quantity, adults, children, total,
                    discount_amount, currency, ?, ?, ? FROM booking.price_quote WHERE id = ?
                RETURNING created_at
                """, java.sql.Timestamp.class, id, r.requestId, hash, r.customerEmail, r.customerPhone, residence,
                room.providerName(), room.branchName(), room.branchAddress(), room.roomName(),
                r.paymentReference, r.payerOrderId, payment.payerAccountId(), r.quoteId).toInstant().toString();
        var body = q.details().deepCopy().put("bookingId", id).put("quoteId", r.quoteId)
                .put("providerName", room.providerName()).put("branchName", room.branchName())
                .put("branchAddress", room.branchAddress()).put("roomName", room.roomName())
                .put("city", room.city()).put("countryCode", id.substring(0, 2)).put("propertyTimeZone", room.timeZone())
                .put("customerEmail", r.customerEmail).put("customerPhone", r.customerPhone)
                .put("customerCountryOfResidence", r.customerCountryOfResidence)
                .put("paymentReference", r.paymentReference).put("payerOrderId", r.payerOrderId)
                .put("bookingStatus", "PENDING_RECEPTIONIST").put("paymentStatus", "CAPTURED")
                .putNull("cancelledBy").putNull("returnPayoutStatus").putNull("returnPayoutReference")
                .putNull("failureCause").put("version", 1).put("createdAt", at).put("updatedAt", at);
        body.set("totalPaid", money(q.total(), "USD"));
        db.update("UPDATE booking.booking SET creation_reply = ?::jsonb WHERE id = ?", body.toString(), id);
        db.update("UPDATE booking.price_quote SET consumed_at = clock_timestamp() WHERE id = ?", r.quoteId);
        return new Reply(201, body);
    }

    public Reply reject(JdbcTemplate db, Request r, String hash, String id, Capture payment, String code) {
        db.update("""
                INSERT INTO booking.return_payout (id, quote_id, payment_reference, attempt_no, amount, currency,
                    payer_paypal_account_id, reply_code, request_id, request_hash)
                VALUES (?, ?, ?, 1, ?, ?, ?, ?, ?, ?)
                """, id, r.quoteId, r.paymentReference, payment.cents(), payment.currency(),
                payment.payerAccountId(), code, r.requestId, hash);
        saveReturnPayoutNotice(db, id);
        return previous(db, r, hash).orElseThrow();
    }

    /** Tells CP about a payout that has no booking (BOOK-04). */
    public void saveReturnPayoutNotice(JdbcTemplate db, String payoutId) {
        db.query("SELECT * FROM booking.return_payout WHERE id = ?", rs -> {
            UUID event = UUID.randomUUID();
            var notice = json.createObjectNode().put("eventId", event.toString()).put("eventType", "PAYOUT_UPDATED")
                    .putNull("booking").put("occurredAt", java.time.Instant.now().toString());
            notice.putObject("returnPayout").put("returnPayoutReference", payoutId).put("quoteId", rs.getString("quote_id"))
                    .put("paymentReference", rs.getString("payment_reference")).put("status", rs.getString("status"))
                    .put("failureCause", rs.getString("failure_cause")).put("version", rs.getInt("version"))
                    .set("amount", money(rs.getInt("amount"), rs.getString("currency")));
            db.update("""
                    INSERT INTO booking.outgoing_message (id, type, quote_id, payload)
                    VALUES (?, 'PAYOUT_UPDATED', ?, ?::jsonb)
                    """, event, rs.getString("quote_id"), notice.toString());
        }, payoutId);
    }

    private ObjectNode money(int cents, String currency) {
        return json.createObjectNode().put("amount", BigDecimal.valueOf(cents, 2)).put("currency", currency);
    }
}
