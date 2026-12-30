package com.roomscanner.provider.booking.internal.service;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.roomscanner.provider.booking.internal.repository.BookingDatabase;
import com.roomscanner.provider.booking.internal.repository.BookingShardRouter;
import com.roomscanner.provider.platform.CpConnection;
import com.roomscanner.provider.platform.CpPassSigner;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Sends saved booking notices to CP (BOOK-04) and keeps retrying until CP replies 200 (D20).
 * The notice row is saved in the same transaction as the booking change, so neither is lost.
 * Both backend copies run this. SKIP LOCKED plus a 5 min hold means only one copy sends each row.
 */
@Component
class BookingNoticeSender {
    private static final int FLAG_AFTER_FAILURES = 10;
    private static final List<Duration> RETRY_WAITS = List.of(Duration.ofSeconds(10), Duration.ofSeconds(30),
            Duration.ofMinutes(1), Duration.ofMinutes(2), Duration.ofMinutes(5), Duration.ofMinutes(10));
    // 10 per round. Worst case 10 x 15 s = 150 s, well inside the 5 min hold in claimDue.
    private static final int BATCH_SIZE = 10;
    private static final Logger log = LoggerFactory.getLogger(BookingNoticeSender.class);

    private final BookingShardRouter router;
    private final CpConnection cp;
    private final CpPassSigner passes;
    private final ObjectMapper json;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    BookingNoticeSender(BookingShardRouter router, CpConnection cp, CpPassSigner passes, ObjectMapper json) {
        this.router = router;
        this.cp = cp;
        this.passes = passes;
        this.json = json;
        if (!cp.configured()) log.warn("CP address is not set (CP_BASE_URL), so booking notices are saved but not sent");
    }

    // failures starts at 1. Past the end of the list, keep using the last wait (10 min).
    static Duration waitAfter(int failures) {
        return RETRY_WAITS.get(Math.min(failures, RETRY_WAITS.size()) - 1);
    }

    // Polls every second instead of sending inside the save. If 1 s is too slow, also send right after the commit.
    @Scheduled(initialDelayString = "${app.notices.poll-ms:1000}", fixedDelayString = "${app.notices.poll-ms:1000}")
    void sendDue() {
        if (!cp.configured()) return;
        for (BookingDatabase database : router.all()) {
            try {
                for (Notice notice : claimDue(database)) {
                    if (Thread.currentThread().isInterrupted()) return; // shutting down; held notices come back later
                    try {
                        deliver(database, notice);
                    } catch (RuntimeException e) {
                        log.warn("Booking notice {} could not be updated; it comes back after its hold", notice.id(), e);
                    }
                }
            } catch (RuntimeException e) {
                log.warn("Booking notices in one database could not be sent this round; trying again next round", e);
            }
        }
    }

    private List<Notice> claimDue(BookingDatabase database) {
        // Take up to 10 due rows and push their next try 5 min out, so the other copy skips them while we send.
        // ARRAY(...) picks the rows once; with a plain IN, Postgres may repeat the pick and take more than 10.
        return database.write(jdbc -> jdbc.query("""
                UPDATE booking.outgoing_message SET next_attempt_at = now() + INTERVAL '5 minutes'
                WHERE id = ANY(ARRAY(SELECT id FROM booking.outgoing_message
                                     WHERE sent_at IS NULL AND next_attempt_at <= now()
                                     ORDER BY next_attempt_at LIMIT ? FOR UPDATE SKIP LOCKED))
                RETURNING id, type, payload::text, attempts, last_error, flagged, created_at
                """, (row, i) -> new Notice(row.getObject("id", UUID.class), row.getString("type"),
                        row.getString("payload"), row.getInt("attempts"), row.getString("last_error"),
                        row.getBoolean("flagged"), row.getTimestamp("created_at").toInstant()),
                BATCH_SIZE));
    }

    private void deliver(BookingDatabase database, Notice notice) {
        String error;
        CompletableFuture<HttpResponse<Void>> call = null;
        try {
            // 5 s to connect, 10 s for CP's reply, 15 s cap on the whole call (send() has no total cap),
            // so one send never outlasts the hold.
            call = http.sendAsync(HttpRequest.newBuilder(URI.create(cp.requireBaseUrl() + "/booking-outcomes"))
                    .timeout(Duration.ofSeconds(10))
                    .header("Content-Type", "application/json")
                    // A pass lasts one minute, so every try signs a new one.
                    .header("Authorization", "Bearer " + passes.sign())
                    .POST(HttpRequest.BodyPublishers.ofString(body(notice)))
                    .build(), HttpResponse.BodyHandlers.discarding());
            int status = call.get(15, TimeUnit.SECONDS).statusCode();
            if (status == 200) {
                markSent(database, notice);
                return;
            }
            error = "CP replied " + status;
        } catch (IOException e) {
            error = "Bad payload: " + e.getMessage();
        } catch (IllegalStateException e) { // no signing key on this server
            error = "Not sent: " + e.getMessage();
        } catch (ExecutionException e) {
            error = "Send failed: " + e.getCause();
        } catch (TimeoutException e) {
            call.cancel(true);
            error = "CP did not reply within 15 s";
        } catch (InterruptedException e) {
            call.cancel(true);
            Thread.currentThread().interrupt(); // not CP's fault: don't count it
            return;
        }
        markFailed(database, notice, error);
    }

    private String body(Notice notice) throws IOException {
        JsonNode node = json.readTree(notice.payload());
        if (!node.isObject()) throw new IOException("Notice payload must be a JSON object");
        ObjectNode body = (ObjectNode) node;
        // CP wants eventId (row id, lets CP drop repeats), eventType, occurredAt, and both objects present even if null.
        body.put("eventId", notice.id().toString());
        body.put("eventType", notice.type());
        body.put("occurredAt", notice.createdAt().truncatedTo(ChronoUnit.MILLIS).toString()); // CP allows up to 3 decimals
        if (!body.has("booking")) body.putNull("booking");
        if (!body.has("returnPayout")) body.putNull("returnPayout");
        return json.writeValueAsString(body);
    }

    private void markSent(BookingDatabase database, Notice notice) {
        database.write(jdbc -> jdbc.update("""
                UPDATE booking.outgoing_message SET sent_at = now(), attempts = attempts + 1, last_error = NULL
                WHERE id = ? AND sent_at IS NULL
                """, notice.id()));
    }

    private void markFailed(BookingDatabase database, Notice notice, String error) {
        int failures = notice.attempts() + 1; // safe to count from what we read: no other copy touches a held row
        // A refusal means our key or pass is wrong. Waiting won't fix that, so tell the team at once.
        boolean refused = isRefusal(error);
        boolean flag = refused || failures >= FLAG_AFTER_FAILURES;
        int updated = database.write(jdbc -> jdbc.update("""
                UPDATE booking.outgoing_message
                SET attempts = ?, last_error = ?, next_attempt_at = now() + make_interval(secs => ?), flagged = flagged OR ?
                WHERE id = ? AND sent_at IS NULL
                """, failures, error, waitAfter(failures).toSeconds(), flag, notice.id()));
        if (updated == 0) return;
        // Warn when refusals start, not on every try.
        if (refused && (!notice.flagged() || !isRefusal(notice.lastError()))) {
            log.warn("CP refused booking notice {} ({}). Check our key and the pass we send. "
                    + "The notice is kept and will be sent again.", notice.id(), error);
        } else if (!refused && failures == FLAG_AFTER_FAILURES) {
            log.warn("Booking notice {} failed {} times and is flagged for the team; still retrying. Last error: {}",
                    notice.id(), failures, error);
        }
    }

    private static boolean isRefusal(String error) {
        return "CP replied 401".equals(error) || "CP replied 403".equals(error);
    }

    private record Notice(UUID id, String type, String payload, int attempts, String lastError, boolean flagged,
                          Instant createdAt) {}
}
