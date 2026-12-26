package com.roomscanner.provider;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.roomscanner.provider.booking.QuoteApi;
import com.roomscanner.provider.booking.QuoteApi.*;
import com.roomscanner.provider.booking.internal.repository.BookingShardRouter;
import java.time.LocalDate;
import java.util.List;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestInfrastructure.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class QuoteTests {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired QuoteApi quotes;
    @Autowired BookingShardRouter router;
    @Autowired @Qualifier("mainJdbcTemplate") JdbcTemplate main;
    final UUID provider = UUID.randomUUID();
    final UUID branch = UUID.randomUUID();
    final UUID room = UUID.randomUUID();
    final LocalDate day = LocalDate.of(2030, 3, 9);

    @BeforeEach
    void minimalMainTablesUntil151Merges() {
        main.execute("""
                CREATE TABLE IF NOT EXISTS city(id uuid PRIMARY KEY, name text, country_code text, time_zone text);
                CREATE TABLE IF NOT EXISTS branch(id uuid PRIMARY KEY, provider_id uuid, city_id uuid, name text, address text);
                CREATE TABLE IF NOT EXISTS room_listing(id uuid PRIMARY KEY, branch_id uuid, name text, quantity int,
                    bed_type text, capacity int, price_per_night int, currency text, provider_category text, provider_bookable boolean);
                CREATE TABLE IF NOT EXISTS provider_payment_account(provider_id uuid PRIMARY KEY, merchant_id text,
                    verified_at timestamptz, client_id_encrypted bytea, client_secret_encrypted bytea);
                """);
    }

    private void listing(String country, int quantity) {
        main.update("INSERT INTO city(id, name, country_code, time_zone) VALUES (?, ?, ?, 'America/New_York')",
                branch, "City " + branch, country);
        main.update("INSERT INTO branch(id, provider_id, city_id, name, address) VALUES (?, ?, ?, 'Bay', '1 Main St')",
                branch, provider, branch);
        main.update("""
                INSERT INTO room_listing(id, branch_id, name, quantity, bed_type, capacity, price_per_night,
                    currency, provider_category, provider_bookable)
                VALUES (?, ?, 'Suite', ?, 'DOUBLE_BED', 2, 1005, 'USD', 'HOTEL', true)
                """, room, branch, quantity);
        main.update("""
                INSERT INTO provider_payment_account(provider_id, merchant_id, verified_at,
                    client_id_encrypted, client_secret_encrypted) VALUES (?, ?, now(), 'test', 'test')
                """, provider, "merchant-" + provider);
    }

    private Request stay(String customer, int from, int to, int rooms, String oldId) {
        return new Request(customer, Tier.PREMIUM, room, day.plusDays(from), day.plusDays(to), rooms, 2, 0, oldId);
    }

    private MockHttpServletRequestBuilder request(Request stay) throws Exception {
        return post("/partner/v1/bookings/quote").contentType("application/json").content(json.writeValueAsBytes(stay));
    }

    private MockHttpServletRequestBuilder cp(Request stay) throws Exception {
        return request(stay).with(user("cp").authorities(() -> "CP_SERVICE"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"US", "CA"})
    void quoteLocksUsdAndExpiresOnThePropertyShard(String country) throws Exception {
        listing(country, 2);
        var stay = stay("buyer", 0, 2, 2, null);
        mvc.perform(request(stay)).andExpect(status().isUnauthorized());
        mvc.perform(request(stay).with(user("staff"))).andExpect(status().isForbidden());
        var response = mvc.perform(cp(stay)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.nights").value(2))
                .andExpect(jsonPath("$.subtotal.amount").value(40.20))
                .andExpect(jsonPath("$.discount.amount").value(0))
                .andExpect(jsonPath("$.discountPolicyId").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.total.amount").value(40.20))
                .andExpect(jsonPath("$.total.currency").value("USD"))
                .andExpect(jsonPath("$.payeeMerchantId").value("merchant-" + provider))
                .andReturn().getResponse().getContentAsString();
        var id = json.readTree(response).get("quoteId").asText();
        assertThat(id).startsWith(country + "-");
        var shard = router.forId(id);
        var seconds = shard.read(db -> db.queryForObject("""
                SELECT extract(epoch FROM expires_at - created_at) FROM booking.price_quote
                WHERE id = ? AND nightly_price = 1005 AND total = 4020 AND discount_percent IS NULL
                """, Integer.class, id));
        assertThat(seconds).isEqualTo(900);
        main.update("UPDATE room_listing SET price_per_night = 9999 WHERE id = ?", room);
        var retry = stay("buyer", 0, 2, 2, id);
        mvc.perform(cp(retry)).andExpect(status().isCreated()).andExpect(content().json(response));
        shard.write(db -> db.update("UPDATE booking.price_quote SET expires_at = now() WHERE id = ?", id));
        mvc.perform(cp(retry)).andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("QUOTE_EXPIRED"));
        mvc.perform(cp(stay("other", 0, 2, 2, null))).andExpect(status().isCreated());
    }

    @Test
    void rejectsInvalidInputBeforeCreatingHolds() throws Exception {
        mvc.perform(cp(stay("buyer", 2, 2, 1, null))).andExpect(status().isBadRequest());
        mvc.perform(cp(stay("buyer", 0, 1, 0, null))).andExpect(status().isBadRequest());
        mvc.perform(cp(stay("buyer", 0, 1, 3, null))).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("QUANTITY_EXCEEDS_GUESTS"));
        mvc.perform(cp(stay("buyer", 0, 1, 1, null))).andExpect(status().isConflict());
    }

    @Test
    void replacementOnlyReleasesTheOldHoldOnSuccess() throws Exception {
        listing("CA", 1);
        var original = quotes.create(stay("buyer", 0, 2, 1, null));
        mvc.perform(cp(stay("buyer", 0, 2, 2, null))).andExpect(status().isConflict());
        var check = stay("buyer", 0, 2, 1, original.quoteId());
        assertThat(quotes.create(check)).isEqualTo(original);
        quotes.create(stay("buyer", 1, 3, 1, null));
        mvc.perform(cp(check)).andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("QUOTE_EXPIRED"));
        mvc.perform(cp(stay("other", 0, 1, 1, null))).andExpect(status().isCreated());
    }

    @Test
    void adjacentStaysUseOneSlotAcrossTheWholePeriod() {
        listing("US", 2);
        quotes.create(stay("a", 0, 1, 1, null));
        quotes.create(stay("b", 1, 2, 1, null));
        quotes.create(stay("c", 0, 2, 1, null));
        assertThatThrownBy(() -> quotes.create(stay("d", 0, 2, 1, null))).isInstanceOf(Rejected.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"PENDING", "CONFIRMED", "CANCELLED"})
    void consumedHoldIsReplacedByBookingOccupancy(String status) throws Exception {
        listing("US", 1);
        var id = quotes.create(stay("buyer", 0, 2, 1, null)).quoteId();
        var shard = router.forId(id);
        shard.write(db -> {
            db.update("UPDATE booking.price_quote SET consumed_at = now() WHERE id = ?", id);
            return db.update("""
                    INSERT INTO booking.booking (id, quote_id, request_id, request_hash, customer_id,
                        customer_email, customer_phone, customer_country, provider_id, branch_id, room_id,
                        provider_name, branch_name, branch_address, room_name, check_in, check_out,
                        room_quantity, adults, children, total_paid, discount_amount, currency,
                        payment_reference, payer_order_id, payer_paypal_account_id, status)
                    SELECT ?, id, id, 'hash', customer_id, 'cp@example.org', '+12025550123', 'US',
                        provider_id, branch_id, room_id, 'Hotel', 'Bay', 'Address', 'Suite', check_in, check_out,
                        room_quantity, adults, children, total, discount_amount, currency, id, 'order', 'payer', ?
                    FROM booking.price_quote WHERE id = ?
                    """, shard.newId(), status, id);
        });
        var calls = new java.util.concurrent.atomic.AtomicInteger();
        if ("CANCELLED".equals(status)) {
            usage.changeQuantity("US", room, java.time.ZoneOffset.UTC, 0, calls::incrementAndGet);
            assertThat(calls).hasValue(1);
        } else {
            assertThatThrownBy(() -> usage.changeQuantity("US", room, java.time.ZoneOffset.UTC, 0, calls::incrementAndGet))
                    .isInstanceOf(com.roomscanner.provider.property.RoomsInUse.InUse.class);
            assertThat(calls).hasValue(0);
        }
        mvc.perform(cp(stay("another", 1, 3, 1, null)))
                .andExpect(status().is(status.equals("CANCELLED") ? 201 : 409));
    }

    @Test
    void onlyOneCustomerGetsTheLastRoom() throws Exception {
        listing("US", 1);
        var barrier = new CyclicBarrier(2);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var results = List.of("first", "second").stream().map(customer -> pool.submit(() -> {
                barrier.await(5, TimeUnit.SECONDS);
                return mvc.perform(cp(stay(customer, 0, 2, 1, null))).andReturn().getResponse().getStatus();
            })).toList();
            assertThat(List.of(results.get(0).get(10, TimeUnit.SECONDS), results.get(1).get(10, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(201, 409);
        }
    }

    @Autowired com.roomscanner.provider.property.RoomsInUse usage;

    @Test
    void propertyMutationRunsOnlyWhileRemainingUnitsCoverPeakUse() {
        listing("CA", 2);
        quotes.create(stay("held", 0, 2, 1, null));
        var zone = java.time.ZoneId.of("America/Toronto");
        var changed = new java.util.concurrent.atomic.AtomicInteger();
        assertThat(usage.freeRooms("CA", room, day, day.plusDays(1), 2)).isEqualTo(1);
        assertThat(usage.freeRooms("CA", room, day.plusDays(2), day.plusDays(3), 2)).isEqualTo(2);
        assertThatThrownBy(() -> usage.changeQuantity("CA", room, zone, 0, changed::incrementAndGet))
                .isInstanceOf(com.roomscanner.provider.property.RoomsInUse.InUse.class);
        usage.changeQuantity("CA", room, zone, 1, changed::incrementAndGet);
        assertThat(changed).hasValue(1);
    }
}
