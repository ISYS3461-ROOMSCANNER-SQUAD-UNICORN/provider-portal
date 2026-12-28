package com.roomscanner.provider.booking.internal.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.roomscanner.provider.booking.BookFromCp;
import com.roomscanner.provider.booking.internal.repository.BookingDatabase;
import com.roomscanner.provider.booking.internal.repository.BookingShardRouter;
import com.roomscanner.provider.booking.internal.repository.BookingStore;
import com.roomscanner.provider.payment.CaptureVerifier;
import com.roomscanner.provider.payment.CaptureVerifier.Capture;
import com.roomscanner.provider.payment.PaymentUnavailableException;
import com.roomscanner.provider.property.BookingInventory;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Service
class BookingService implements BookFromCp {
    private final BookingShardRouter router;
    private final BookingStore store;
    private final BookingInventory inventory;
    private final CaptureVerifier payments;
    private final ObjectMapper json;
    private final JdbcTemplate main;
    private final TransactionTemplate coordinator;

    BookingService(BookingShardRouter router, BookingStore store, BookingInventory inventory,
                   CaptureVerifier payments, ObjectMapper json,
                   @Qualifier("mainJdbcTemplate") JdbcTemplate main,
                   @Qualifier("transactionManager") PlatformTransactionManager manager) {
        this.router = router;
        this.store = store;
        this.inventory = inventory;
        this.payments = payments;
        this.json = json;
        this.main = main;
        this.coordinator = new TransactionTemplate(manager);
    }

    @Override
    public Reply create(Request r) {
        String hash = fingerprint(r);
        String country = r.quoteId.substring(0, 2);
        var shard = router.forId(r.quoteId);
        var other = router.forBranchCountry(country.equals("CA") ? "US" : "CA");
        var prior = shard.read(db -> store.previous(db, r, hash));
        if (prior.isPresent()) return prior.get();
        var foreign = other.read(db -> store.previous(db, r, hash));
        if (foreign.isPresent()) return foreign.get();

        var residence = Locale.getISOCountries(Locale.IsoCountryCode.PART1_ALPHA2).stream()
                .filter(code -> code.equalsIgnoreCase(r.customerCountryOfResidence)
                        || Locale.of("", code).getDisplayCountry(Locale.ENGLISH)
                        .equalsIgnoreCase(r.customerCountryOfResidence)).findFirst();
        if (residence.isEmpty()) return Reply.error(400, "VALIDATION_FAILED", r.requestId);
        var quote = shard.read(db -> store.quote(db, r.quoteId)).orElse(null);
        if (quote == null || r.details().entrySet().stream().anyMatch(entry ->
                !entry.getValue().equals(quote.details().get(entry.getKey())))) {
            return Reply.error(422, "QUOTE_MISMATCH", r.requestId);
        }
        // No connection or room lock is held during the remote capture check.
        Optional<Capture> verified;
        try {
            verified = payments.verify(quote.provider(), r.paymentReference, r.payerOrderId)
                    .filter(c -> r.quoteId.equals(c.customId()));
        } catch (PaymentUnavailableException unknown) {
            // Nothing is saved, so CP can send the same request again.
            return Reply.error(503, "PAYMENT_SERVICE_UNAVAILABLE", r.requestId);
        }
        if (verified.isEmpty()) return Reply.error(422, "PAYMENT_NOT_VERIFIED", r.requestId);

        // CP request IDs are global. Serialize the final lookup across shards on Main.
        // Only the chosen booking shard writes data, and commits before these locks release.
        return coordinator.execute(tx -> {
            lock(main, "request:" + r.requestId);
            lock(main, "payment:" + r.paymentReference);
            return other.read(db -> store.previous(db, r, hash)).orElseGet(() ->
                    commit(shard, r, hash, country, residence.get(), verified.get(), quote.room()));
        });
    }

    private Reply commit(BookingDatabase shard, Request r, String hash, String country, String residence,
                         Capture capture, java.util.UUID roomId) {
        return shard.write(db -> {
            lock(db, roomId.toString());
            var prior = store.previous(db, r, hash);
            if (prior.isPresent()) return prior.get();
            var quote = store.quote(db, r.quoteId).orElseThrow();
            if (capture.cents() != quote.total() || !"USD".equals(capture.currency())) {
                return store.reject(db, r, hash, shard.newId(), capture, "PAYMENT_AMOUNT_MISMATCH");
            }
            var room = inventory.find(quote.provider(), quote.branch(), quote.room(), country);
            if (quote.used() || room.isEmpty() || !store.fits(db, r.quoteId, room.get().quantity())) {
                return store.reject(db, r, hash, shard.newId(), capture, "ROOM_NOT_AVAILABLE");
            }
            return store.reserve(db, r, hash, shard.newId(), quote, room.get(), residence, capture);
        });
    }

    private static void lock(JdbcTemplate db, String key) {
        db.queryForObject("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", Object.class, key);
    }

    private String fingerprint(Request r) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(json.writeValueAsBytes(r)));
        } catch (JsonProcessingException | NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
