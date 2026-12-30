package com.roomscanner.provider.booking.internal.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.roomscanner.provider.TestInfrastructure;
import com.roomscanner.provider.booking.internal.repository.BookingDatabase;
import com.roomscanner.provider.booking.internal.repository.BookingShardRouter;
import com.roomscanner.provider.payment.PaymentUnavailableException;
import com.roomscanner.provider.payment.PayoutRefusedException;
import com.roomscanner.provider.payment.PayoutSender;
import com.roomscanner.provider.payment.PayoutSender.Payout;
import com.roomscanner.provider.payment.PayoutSender.Result;
import com.roomscanner.provider.payment.PayoutSender.Status;
import com.roomscanner.provider.property.BranchLocations;
import com.roomscanner.provider.property.BranchLocations.Location;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@SpringBootTest(properties = "app.notices.poll-ms=3600000") // the notices must still be there to read
@ActiveProfiles("test")
@Import(TestInfrastructure.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class PayoutJobTests {
    @Autowired PayoutJob job;
    @Autowired BookingShardRouter router;
    @Autowired ObjectMapper json;
    @Autowired @Qualifier("mainJdbcTemplate") JdbcTemplate main;
    @MockitoBean PayoutSender paypal;
    @MockitoBean BranchLocations locations;
    private final UUID hotel = UUID.randomUUID();
    private final UUID branch = UUID.randomUUID();

    @BeforeEach
    void paypalTakesEveryPayout() {
        when(locations.findAll(any())).thenReturn(Map.of(branch, new Location("New York", "America/New_York")));
        when(paypal.send(any(), any())).thenReturn(Optional.of("BATCH-1"));
        when(paypal.check(any(), any())).thenReturn(new Result(Status.PENDING, null));
    }

    @AfterEach
    void emptyTables() {
        // Free the lock, never delete its row: ShedLock remembers the row exists and only updates it.
        main.update("UPDATE shedlock SET lock_until = locked_at");
        for (BookingDatabase database : router.all()) {
            database.write(db -> {
                db.execute("TRUNCATE booking.outgoing_message, booking.return_payout, booking.booking, booking.price_quote");
                return null;
            });
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"US", "CA"})
    void sendsOnceThenChecksUntilItSucceeds(String country) throws IOException {
        String refund = refund(country, true);

        job.run();
        verify(paypal).send(hotel, new Payout(refund, "BUYER-1", 1005, "USD"));
        assertThat(row(refund)).containsEntry("status", "PENDING").containsEntry("paypal_batch_id", "BATCH-1")
                .containsEntry("version", 1);
        assertThat(notices(refund)).isEmpty(); // sent is not a result, so CP hears nothing yet

        job.run();
        assertThat(row(refund)).containsEntry("status", "PENDING");

        when(paypal.check(hotel, "BATCH-1")).thenReturn(new Result(Status.SUCCEEDED, null));
        job.run();
        job.run();
        verify(paypal, times(1)).send(any(), any());
        verify(paypal, times(2)).check(any(), any());
        assertThat(row(refund)).containsEntry("status", "SUCCEEDED").containsEntry("version", 2);

        JsonNode notice = onlyNotice(refund);
        assertThat(notice.path("eventType").asText()).isEqualTo("PAYOUT_UPDATED");
        assertThat(notice.path("returnPayout").isNull()).isTrue();
        assertThat(notice.at("/booking/returnPayoutStatus").asText()).isEqualTo("SUCCEEDED");
        assertThat(notice.at("/booking/returnPayoutReference").asText()).isEqualTo(refund);
        assertThat(notice.at("/booking/version").asInt()).isEqualTo(4); // the cancelled booking was at 3
    }

    @Test
    void aRefusedRefundFailsWithPayPalsReasonAndIsNotSentAgain() throws IOException {
        String refund = refund("US", true);
        when(paypal.send(any(), any())).thenThrow(new PayoutRefusedException("Not enough funds"));

        job.run();
        job.run();

        verify(paypal, times(1)).send(any(), any());
        assertThat(row(refund)).containsEntry("status", "FAILED").containsEntry("failure_cause", "Not enough funds");
        JsonNode notice = onlyNotice(refund);
        assertThat(notice.at("/booking/returnPayoutStatus").asText()).isEqualTo("FAILED");
        assertThat(notice.at("/booking/failureCause").asText()).isEqualTo("Not enough funds");
    }

    @Test
    void anUnsureAnswerIsSentAgainUnderTheSamePayoutId() {
        String refund = refund("US", true);
        when(paypal.send(any(), any()))
                .thenThrow(new PaymentUnavailableException("PayPal is down", new IOException("timeout")))
                .thenReturn(Optional.of("BATCH-1"));

        job.run();
        assertThat(row(refund)).containsEntry("status", "PENDING").containsEntry("sent_at", null);
        job.run();

        verify(paypal, times(2)).send(hotel, new Payout(refund, "BUYER-1", 1005, "USD"));
        assertThat(row(refund)).containsEntry("paypal_batch_id", "BATCH-1");
    }

    @Test
    void aRefundWithNoBookingTellsCpInReturnPayout() throws IOException {
        String refund = refund("CA", false);
        when(paypal.check(any(), any())).thenReturn(new Result(Status.FAILED, "Account closed"));

        job.run();
        job.run();

        JsonNode notice = onlyNotice(refund);
        assertThat(notice.path("booking").isNull()).isTrue();
        JsonNode payout = notice.path("returnPayout");
        assertThat(payout.path("returnPayoutReference").asText()).isEqualTo(refund);
        assertThat(payout.path("status").asText()).isEqualTo("FAILED");
        assertThat(payout.path("failureCause").asText()).isEqualTo("Account closed");
        assertThat(payout.path("version").asInt()).isEqualTo(2);
        assertThat(payout.at("/amount/amount").decimalValue()).isEqualByComparingTo("10.05");
    }

    @Test
    void aRefundPayPalKnowsButCannotNameIsLeftForAPerson() {
        String refund = refund("US", true);
        when(paypal.send(any(), any())).thenReturn(Optional.empty());

        job.run();
        job.run();

        verify(paypal, times(1)).send(any(), any());
        verify(paypal, never()).check(any(), any());
        assertThat(row(refund)).containsEntry("status", "PENDING").containsEntry("paypal_batch_id", null);
        assertThat(row(refund).get("sent_at")).isNotNull();
    }

    @Test
    void aRefundStillUnsentAfter25DaysIsNeverSent() {
        String refund = refund("US", true);
        change(refund, "created_at = now() - INTERVAL '26 days'");

        job.run();

        verifyNoInteractions(paypal);
        assertThat(row(refund).get("sent_at")).isNotNull();
    }

    @Test
    void stuckRefundsDoNotBlockTheOthers() {
        for (int n = 0; n < 10; n++) refund("US", true);
        when(paypal.send(any(), any())).thenThrow(new PaymentUnavailableException("No keys", new IOException("no keys")));
        job.run();
        String newer = refund("US", true);

        job.run();
        job.run();

        verify(paypal).send(any(), argThat(payout -> payout != null && payout.id().equals(newer)));
    }

    @Test
    void doesNothingWhileTheOtherCopyRunsTheJob() {
        refund("US", true);
        main.update("""
                INSERT INTO shedlock(name, lock_until, locked_at, locked_by)
                VALUES ('return-payouts', timezone('utc', now()) + INTERVAL '5 minutes', timezone('utc', now()), 'other copy')
                ON CONFLICT (name) DO UPDATE SET lock_until = EXCLUDED.lock_until
                """);

        job.run();

        verifyNoInteractions(paypal);
    }

    @Test
    void aResultTheOtherCopyAlreadySavedIsNotSavedAgain() {
        String refund = refund("US", true);
        job.run();
        when(paypal.check(any(), any())).thenAnswer(call -> {
            change(refund, "status = 'SUCCEEDED', version = 2"); // the other copy is faster
            return new Result(Status.SUCCEEDED, null);
        });

        job.run();

        assertThat(row(refund)).containsEntry("version", 2);
        assertThat(notices(refund)).isEmpty();
    }

    @Test
    void theResultIsNotSavedWithoutItsNotice() {
        String refund = refund("US", true);
        job.run();
        when(paypal.check(any(), any())).thenReturn(new Result(Status.SUCCEEDED, null));
        when(locations.findAll(any())).thenReturn(Map.of()); // the notice cannot be written

        job.run();
        assertThat(row(refund)).containsEntry("status", "PENDING").containsEntry("version", 1);

        when(locations.findAll(any())).thenReturn(Map.of(branch, new Location("New York", "America/New_York")));
        job.run();
        assertThat(row(refund)).containsEntry("status", "SUCCEEDED").containsEntry("version", 2);
    }

    /** A cancelled booking with its saved refund, or a refund for a payment that never became a booking. */
    private String refund(String country, boolean withBooking) {
        BookingDatabase database = router.forBranchCountry(country);
        String quote = database.newId();
        String booking = withBooking ? database.newId() : null;
        String refund = database.newId();
        database.write(db -> {
            db.update("""
                    INSERT INTO booking.price_quote(id, customer_id, membership_tier, provider_id, branch_id,
                        room_id, check_in, check_out, room_quantity, adults, children, nightly_price,
                        subtotal, discount_amount, total, currency, expires_at, consumed_at)
                    VALUES (?, 'customer', 'STANDARD', ?, ?, ?, '2027-02-01', '2027-02-02', 1, 2, 0, 1005,
                        1005, 0, 1005, 'USD', now(), now())
                    """, quote, hotel, branch, UUID.randomUUID());
            if (withBooking) db.update("""
                    INSERT INTO booking.booking (id, quote_id, request_id, request_hash, customer_id,
                        customer_email, customer_phone, customer_country, provider_id, branch_id, room_id,
                        provider_name, branch_name, branch_address, room_name, check_in, check_out,
                        room_quantity, adults, children, total_paid, discount_amount, currency,
                        payment_reference, payer_order_id, payer_paypal_account_id, status, cancelled_by, version)
                    SELECT ?, id, id, 'hash', customer_id, 'owner@example.org', '+12125550123', 'US',
                        provider_id, branch_id, room_id, 'Hotel', 'Branch', 'Street', 'Suite', check_in, check_out,
                        room_quantity, adults, children, total, discount_amount, currency, id, 'order', 'BUYER-1',
                        'CANCELLED', 'CUSTOMER', 3
                    FROM booking.price_quote WHERE id = ?
                    """, booking, quote);
            return db.update("""
                    INSERT INTO booking.return_payout (id, quote_id, booking_id, payment_reference, attempt_no, amount,
                        currency, payer_paypal_account_id) VALUES (?, ?, ?, ?, 1, 1005, 'USD', 'BUYER-1')
                    """, refund, quote, booking, quote);
        });
        return refund;
    }

    private void change(String refund, String assignment) {
        router.forId(refund).write(db -> db.update("UPDATE booking.return_payout SET " + assignment + " WHERE id = ?", refund));
    }

    private Map<String, Object> row(String refund) {
        return router.forId(refund).read(db -> db.queryForMap("SELECT * FROM booking.return_payout WHERE id = ?", refund));
    }

    private List<String> notices(String refund) {
        return router.forId(refund).read(db -> db.queryForList("SELECT payload::text FROM booking.outgoing_message", String.class));
    }

    private JsonNode onlyNotice(String refund) throws IOException {
        assertThat(notices(refund)).hasSize(1);
        return json.readTree(notices(refund).getFirst());
    }
}
