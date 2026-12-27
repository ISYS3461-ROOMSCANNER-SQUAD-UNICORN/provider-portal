package com.roomscanner.provider.booking.internal.service;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.roomscanner.provider.TestInfrastructure;
import com.roomscanner.provider.booking.internal.repository.BookingDatabase;
import com.roomscanner.provider.booking.internal.repository.BookingShardRouter;
import com.roomscanner.provider.platform.CpConnection;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

/** A small local server stands in for CP so each reply code can be tested. */
@SpringBootTest(properties = "app.notices.poll-ms=3600000") // the test calls sendDue() itself
@ActiveProfiles("test")
@Import(TestInfrastructure.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class BookingNoticeSenderTests {
    private static final AtomicInteger replyCode = new AtomicInteger(200);
    private static final List<String> received = new CopyOnWriteArrayList<>();
    private static volatile CountDownLatch replyGate; // when set, the fake CP waits on it before replying
    private static final HttpServer cp = startCp();

    @Autowired BookingNoticeSender sender;
    @Autowired BookingShardRouter router;
    @Autowired ObjectMapper json;

    @DynamicPropertySource
    static void cpAddress(DynamicPropertyRegistry registry) {
        registry.add("app.cp.base-url", () -> "http://127.0.0.1:" + cp.getAddress().getPort() + "/partner/v1");
    }

    @AfterAll
    static void stopCp() { cp.stop(0); }

    @BeforeEach
    void resetFakeCp() {
        replyCode.set(200);
        replyGate = null;
        received.clear();
    }

    @AfterEach
    void emptyTables() {
        for (BookingDatabase database : router.all()) {
            database.write(jdbc -> {
                jdbc.execute("TRUNCATE booking.outgoing_message, booking.return_payout, booking.booking, booking.price_quote");
                return null;
            });
        }
    }

    @Test
    void waitsGrowThenStayAtTenMinutes() {
        assertThat(List.of(1, 2, 3, 4, 5, 6, 50).stream().map(BookingNoticeSender::waitAfter).toList())
                .containsExactly(Duration.ofSeconds(10), Duration.ofSeconds(30), Duration.ofMinutes(1),
                        Duration.ofMinutes(2), Duration.ofMinutes(5), Duration.ofMinutes(10), Duration.ofMinutes(10));
    }

    @ParameterizedTest
    @ValueSource(strings = {"US", "CA"})
    void acceptedNoticeIsSentOnceWithItsEventId(String country) throws IOException {
        BookingDatabase database = router.forBranchCountry(country);
        UUID id = notice(database, 0);
        database.write(jdbc -> jdbc.update("UPDATE booking.outgoing_message SET created_at = '2026-12-01T10:00:00.123456Z'"));

        sender.sendDue();
        sender.sendDue();

        assertThat(received).hasSize(1);
        JsonNode body = json.readTree(received.get(0));
        assertThat(body.get("eventId").asText()).isEqualTo(id.toString());
        assertThat(body.get("eventType").asText()).isEqualTo("BOOKING_CONFIRMED");
        assertThat(body.at("/booking/version").asInt()).isEqualTo(1);
        assertThat(body.get("returnPayout").isNull()).isTrue();
        // When the row was saved, cut to the 3 decimals tools/fake-cp/validation.mjs allows.
        assertThat(body.get("occurredAt").asText()).isEqualTo("2026-12-01T10:00:00.123Z");
        assertThat(row(database, id, "sent_at IS NOT NULL")).isTrue();
        assertThat(row(database, id, "attempts = 1 AND last_error IS NULL")).isTrue();
    }

    @Test
    void non200IsRetriedLater() {
        BookingDatabase database = router.forBranchCountry("US");
        UUID id = notice(database, 0);
        replyCode.set(202);

        sender.sendDue();
        sender.sendDue(); // not due again yet

        assertThat(received).hasSize(1);
        assertThat(row(database, id, "sent_at IS NULL AND attempts = 1 AND last_error = 'CP replied 202'")).isTrue();
        assertThat(row(database, id, "next_attempt_at BETWEEN now() + INTERVAL '8 seconds' AND now() + INTERVAL '11 seconds'"))
                .isTrue();
        assertThat(row(database, id, "NOT flagged")).isTrue();
    }

    @Test
    void tenthFailureFlagsButKeepsSending() {
        BookingDatabase database = router.forBranchCountry("US");
        UUID id = notice(database, 8);
        replyCode.set(503);

        sender.sendDue();
        assertThat(row(database, id, "NOT flagged AND attempts = 9")).isTrue();

        makeAllDue(database);
        sender.sendDue();
        assertThat(row(database, id, "flagged AND attempts = 10 AND sent_at IS NULL")).isTrue();
        assertThat(row(database, id, "next_attempt_at > now() + INTERVAL '9 minutes'")).isTrue();

        makeAllDue(database);
        replyCode.set(200);
        sender.sendDue();

        assertThat(row(database, id, "sent_at IS NOT NULL AND attempts = 11")).isTrue();
    }

    @Test
    void noReplyIsRetriedLater() {
        BookingDatabase database = router.forBranchCountry("US");
        UUID id = notice(database, 0);

        // Nothing listens on port 1, so the connection is refused.
        CpConnection deadCp = new CpConnection(false, URI.create("http://127.0.0.1:1/partner/v1"));
        new BookingNoticeSender(router, deadCp, json).sendDue();

        assertThat(row(database, id, "sent_at IS NULL AND attempts = 1 AND last_error LIKE 'Send failed%'")).isTrue();
    }

    @Test
    void oneRoundTakesAtMostTenNotices() {
        BookingDatabase database = router.forBranchCountry("US");
        // Postgres believes the table has one row, which is when it may repeat the pick (see claimDue).
        notice(database, 0);
        database.write(jdbc -> { jdbc.execute("ANALYZE booking.outgoing_message"); return null; });
        for (int i = 0; i < 24; i++) notice(database, 0);

        sender.sendDue();

        assertThat(received).hasSize(10);
    }

    @Test
    void rowLockedByOtherCopyIsSkipped() throws Exception {
        BookingDatabase database = router.forBranchCountry("US");
        UUID id = notice(database, 0);
        CountDownLatch locked = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        CompletableFuture<Void> otherCopy = CompletableFuture.runAsync(() -> database.write(jdbc -> {
            jdbc.queryForList("SELECT id FROM booking.outgoing_message WHERE id = ? FOR UPDATE", id);
            locked.countDown();
            try { release.await(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            return null;
        }));
        assertThat(locked.await(10, TimeUnit.SECONDS)).isTrue();

        try {
            assertThat(CompletableFuture.runAsync(sender::sendDue)).succeedsWithin(Duration.ofSeconds(5)); // doesn't wait
        } finally {
            release.countDown();
        }
        otherCopy.get(10, TimeUnit.SECONDS);

        assertThat(received).isEmpty();
        sender.sendDue();
        assertThat(received).hasSize(1);
    }

    @Test
    void rowBeingSentIsSkippedByOtherCopy() throws Exception {
        notice(router.forBranchCountry("US"), 0);
        replyGate = new CountDownLatch(1);

        CompletableFuture<Void> first = CompletableFuture.runAsync(sender::sendDue);
        long deadline = System.currentTimeMillis() + 10_000;
        while (received.isEmpty() && System.currentTimeMillis() < deadline) Thread.sleep(20);
        assertThat(received).hasSize(1); // first copy is waiting for CP's reply

        CompletableFuture<Void> second = CompletableFuture.runAsync(sender::sendDue);
        assertThat(second).succeedsWithin(Duration.ofSeconds(5)); // nothing due, so it returns at once
        replyGate.countDown();
        first.get(10, TimeUnit.SECONDS);

        assertThat(received).hasSize(1);
    }

    private UUID notice(BookingDatabase database, int attempts) {
        String quote = database.newId();
        UUID id = UUID.randomUUID();
        database.write(jdbc -> {
            jdbc.update("""
                    INSERT INTO booking.price_quote
                    (id, customer_id, membership_tier, provider_id, branch_id, room_id, check_in, check_out,
                     room_quantity, adults, children, nightly_price, subtotal, discount_amount, total, currency, expires_at)
                    VALUES (?, 'cp-customer', 'STANDARD', ?, ?, ?, DATE '2026-12-18', DATE '2026-12-20',
                            1, 2, 0, 12000, 24000, 0, 24000, 'USD', CURRENT_TIMESTAMP + INTERVAL '15 minutes')
                    """, quote, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
            jdbc.update("""
                    INSERT INTO booking.outgoing_message (id, type, quote_id, payload, attempts)
                    VALUES (?, 'BOOKING_CONFIRMED', ?, '{"booking":{"version":1}}'::jsonb, ?)
                    """, id, quote, attempts);
            return null;
        });
        return id;
    }

    private void makeAllDue(BookingDatabase database) {
        database.write(jdbc -> jdbc.update("UPDATE booking.outgoing_message SET next_attempt_at = now()"));
    }

    private boolean row(BookingDatabase database, UUID id, String condition) {
        return database.read(jdbc -> jdbc.queryForObject(
                "SELECT count(*) FROM booking.outgoing_message WHERE id = ? AND " + condition, Integer.class, id)) == 1;
    }

    private static HttpServer startCp() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/partner/v1/booking-outcomes", exchange -> {
                received.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                CountDownLatch gate = replyGate;
                if (gate != null) {
                    try { gate.await(10, TimeUnit.SECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                }
                byte[] reply = "{\"accepted\":true}".getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(replyCode.get(), reply.length);
                exchange.getResponseBody().write(reply);
                exchange.close();
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
