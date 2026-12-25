package com.roomscanner.provider;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.roomscanner.provider.booking.BookFromCp;
import com.roomscanner.provider.booking.BookFromCp.Request;
import com.roomscanner.provider.booking.internal.repository.BookingShardRouter;
import com.roomscanner.provider.payment.CaptureVerifier;
import com.roomscanner.provider.payment.CaptureVerifier.Capture;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestInfrastructure.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class BookFromCpTests {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired BookFromCp bookings;
    @Autowired BookingShardRouter router;
    @Autowired @Qualifier("mainJdbcTemplate") JdbcTemplate main;
    @MockitoBean CaptureVerifier payments;
    final UUID provider = UUID.randomUUID();
    final UUID branch = UUID.randomUUID();
    final UUID room = UUID.randomUUID();

    @BeforeEach
    void propertyFixtureUntilMainMigrationsLand() {
        main.execute("""
                CREATE TABLE IF NOT EXISTS provider_account(id uuid PRIMARY KEY, company_name text, email text, phone text, country_of_residence text, address text, password_hash text, status text);
                CREATE TABLE IF NOT EXISTS city(id uuid PRIMARY KEY, name text, country_code text, time_zone text);
                CREATE TABLE IF NOT EXISTS branch(id uuid PRIMARY KEY, provider_id uuid, city_id uuid, name text, address text);
                CREATE TABLE IF NOT EXISTS room_listing(id uuid PRIMARY KEY, branch_id uuid, name text, quantity int, bed_type text, capacity int, price_per_night int, currency text, provider_category text);
                """);
    }

    private void listing(String country) {
        main.update("""
                INSERT INTO provider_account(id, company_name, email, phone, country_of_residence,
                    address, password_hash, status) VALUES (?, 'Hotel', ?, ?, ?, 'Main St', 'fixture', 'ACTIVE')
                """, provider, provider + "@example.org", provider.toString(), country);
        main.update("INSERT INTO city(id, name, country_code, time_zone) VALUES (?, ?, ?, 'America/New_York')",
                branch, "City " + branch, country);
        main.update("INSERT INTO branch(id, provider_id, city_id, name, address) VALUES (?, ?, ?, 'Central', 'Main St')",
                branch, provider, branch);
        main.update("""
                INSERT INTO room_listing(id, branch_id, name, quantity, bed_type, capacity, price_per_night,
                    currency, provider_category) VALUES (?, ?, 'Suite', 1, 'DOUBLE_BED', 2, 5025, 'USD', 'HOTEL')
                """, room, branch);
    }

    private Request request(String country) {
        var shard = router.forBranchCountry(country);
        var r = new Request();
        r.quoteId = shard.newId();
        r.requestId = UUID.randomUUID().toString();
        r.paymentReference = "capture-" + r.requestId;
        r.payerOrderId = "order";
        r.customerEmail = "cp@example.org";
        r.customerPhone = "+12125550123";
        r.customerCountryOfResidence = "Canada";
        shard.write(db -> db.update("""
                INSERT INTO booking.price_quote (id, customer_id, membership_tier, provider_id, branch_id, room_id,
                    check_in, check_out, room_quantity, adults, children, nightly_price, subtotal, discount_amount,
                    total, currency, expires_at)
                VALUES (?, 'guest', 'STANDARD', ?, ?, ?, current_date + 2, current_date + 3, 1, 2, 0,
                    5025, 5025, 0, 5025, 'USD', now() - interval '1 minute')
                """, r.quoteId, provider, branch, room));
        when(payments.verify(provider, r.paymentReference, r.payerOrderId)).thenReturn(
                Optional.of(new Capture(r.quoteId, "payer", 5025, "USD")));
        return r;
    }

    @ParameterizedTest
    @ValueSource(strings = {"US", "CA"})
    void partnerOnlyCreatesOnceAndReplaysEvenAfterExpiry(String country) throws Exception {
        listing(country);
        var r = request(country);
        var post = post("/partner/v1/bookings").contentType("application/json").content(json.writeValueAsBytes(r));
        mvc.perform(post).andExpect(status().isUnauthorized());
        mvc.perform(post.with(user("staff"))).andExpect(status().isForbidden());
        post.with(user("cp").authorities(() -> "CP_SERVICE"));
        var first = mvc.perform(post).andExpect(status().isCreated())
                .andExpect(jsonPath("$.bookingStatus").value("PENDING_RECEPTIONIST"))
                .andExpect(jsonPath("$.totalPaid.amount").value(50.25))
                .andExpect(jsonPath("$.countryCode").value(country))
                .andReturn().getResponse().getContentAsString();
        mvc.perform(post).andExpect(status().isOk()).andExpect(content().json(first));
        verify(payments, times(1)).verify(any(), any(), any());
        r.customerPhone = "+12025550123";
        assertThat(bookings.create(r).body().path("code").asText()).isEqualTo("DUPLICATE_REQUEST_CONFLICT");
        r.requestId += "-another";
        assertThat(bookings.create(r).body().path("code").asText()).isEqualTo("PAYMENT_ALREADY_USED");
    }

    @Test
    void wrongQuoteNeverPaysOutAndVerifiedMismatchReturnsActualAmount() {
        var r = request("US");
        when(payments.verify(any(), any(), any())).thenReturn(Optional.of(new Capture("other", "payer", 1, "USD")));
        assertThat(bookings.create(r).body().path("code").asText()).isEqualTo("PAYMENT_NOT_VERIFIED");
        when(payments.verify(any(), any(), any())).thenReturn(Optional.of(new Capture(r.quoteId, "payer", 750, "CAD")));
        var reply = bookings.create(r);
        assertThat(reply.status()).isEqualTo(422);
        assertThat(reply.body().path("code").asText()).isEqualTo("PAYMENT_AMOUNT_MISMATCH");
        assertThat(bookings.create(r)).isEqualTo(reply);
        var amount = router.forId(r.quoteId).read(db -> db.queryForObject("""
                SELECT amount FROM booking.return_payout WHERE quote_id = ? AND currency = 'CAD'
                """, Integer.class, r.quoteId));
        assertThat(amount).isEqualTo(750);
    }

    @Test
    void activeHoldProtectsItsOwnerAndIsReplacedByOneReservation() {
        listing("CA");
        var owner = request("CA");
        var late = request("CA");
        var shard = router.forId(owner.quoteId);
        shard.write(db -> db.update("""
                UPDATE booking.price_quote SET expires_at = now() + interval '15 minutes' WHERE id = ?
                """, owner.quoteId));
        assertThat(bookings.create(late).status()).isEqualTo(409);
        assertThat(bookings.create(owner).status()).isEqualTo(201);
        var consumed = shard.read(db -> db.queryForObject(
                "SELECT consumed_at IS NOT NULL FROM booking.price_quote WHERE id = ?", Boolean.class, owner.quoteId));
        assertThat(consumed).isTrue();
        var another = request("CA");
        another.quoteId = owner.quoteId;
        when(payments.verify(provider, another.paymentReference, another.payerOrderId))
                .thenReturn(Optional.of(new Capture(owner.quoteId, "payer", 5025, "USD")));
        assertThat(bookings.create(another).body().path("code").asText()).isEqualTo("ROOM_NOT_AVAILABLE");
    }

    @Test
    void quoteMismatchDoesNotContactPayment() {
        var r = request("CA");
        r.add("adults", json.valueToTree(9));
        assertThat(bookings.create(r).body().path("code").asText()).isEqualTo("QUOTE_MISMATCH");
        verifyNoInteractions(payments);
    }

    @Test
    void oneRequestIdCannotCommitOnTwoShards() throws Exception {
        listing("US");
        var a = request("US");
        var b = request("CA");
        b.requestId = a.requestId;
        // The second room is unavailable. Both a booking and a payout are durable outcomes.
        var barrier = new CyclicBarrier(2);
        when(payments.verify(any(), any(), any())).thenAnswer(invocation -> {
            barrier.await(5, TimeUnit.SECONDS);
            var r = a.paymentReference.equals(invocation.getArgument(1)) ? a : b;
            return Optional.of(new Capture(r.quoteId, "payer", 5025, "USD"));
        });
        try (var workers = Executors.newFixedThreadPool(2)) {
            var one = workers.submit(() -> bookings.create(a));
            var two = workers.submit(() -> bookings.create(b));
            var x = one.get(12, TimeUnit.SECONDS);
            var y = two.get(12, TimeUnit.SECONDS);
            assertThat(java.util.List.of(x.body().path("code").asText(), y.body().path("code").asText()))
                    .containsOnlyOnce("DUPLICATE_REQUEST_CONFLICT");
            assertThat(x.status() == 201 || y.body().has("returnPayoutReference")).isTrue();
        }
    }

    @Test
    void racingExpiredHoldsProduceOneBookingAndOneDurableReturn() throws Exception {
        listing("US");
        var a = request("US");
        var b = request("US");
        var barrier = new CyclicBarrier(2);
        when(payments.verify(any(), any(), any())).thenAnswer(invocation -> {
            barrier.await(5, TimeUnit.SECONDS);
            var r = a.paymentReference.equals(invocation.getArgument(1)) ? a : b;
            return Optional.of(new Capture(r.quoteId, "payer", 5025, "USD"));
        });
        try (var workers = Executors.newFixedThreadPool(2)) {
            var one = workers.submit(() -> bookings.create(a));
            var two = workers.submit(() -> bookings.create(b));
            var x = one.get(12, TimeUnit.SECONDS);
            var y = two.get(12, TimeUnit.SECONDS);
            assertThat(java.util.List.of(x.status(), y.status())).containsExactlyInAnyOrder(201, 409);
            var lost = x.status() == 409 ? a : b;
            var refusal = x.status() == 409 ? x : y;
            assertThat(refusal.body().path("code").asText()).isEqualTo("ROOM_NOT_AVAILABLE");
            assertThat(refusal.body().path("returnPayoutStatus").asText()).isEqualTo("PENDING");
            assertThat(bookings.create(lost)).isEqualTo(refusal);
            var notices = router.forId(lost.quoteId).read(db -> db.queryForObject(
                    "SELECT count(*) FROM booking.outgoing_message WHERE quote_id = ?", Integer.class, lost.quoteId));
            assertThat(notices).isOne();
        }
    }
}
