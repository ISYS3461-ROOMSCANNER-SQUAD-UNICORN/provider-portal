package com.roomscanner.provider;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.roomscanner.provider.booking.internal.repository.BookingShardRouter;
import java.time.Instant;
import java.sql.Timestamp;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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

import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestInfrastructure.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class CustomerBookingTests extends SignedCpTestSupport {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired BookingShardRouter router;
    @Autowired @Qualifier("mainJdbcTemplate") JdbcTemplate main;
    final String owner = UUID.randomUUID().toString();
    final UUID provider = UUID.randomUUID();
    final UUID us = UUID.randomUUID();
    final UUID ca = UUID.randomUUID();

    @BeforeEach
    void locations() {
        for (UUID id : List.of(us, ca)) {
            main.update("INSERT INTO city(id, name, country_code, time_zone) VALUES (?, ?, ?, ?)",
                    id, "City " + id, id.equals(us) ? "US" : "CA", id.equals(us) ? "America/New_York" : "America/Toronto");
            main.update("INSERT INTO branch(id, provider_id, city_id, name, address) VALUES (?, ?, ?, 'New', 'New St')",
                    id, provider, id);
        }
    }

    private String seed(String country, String customer, UUID hotel, int seconds) {
        var shard = router.forBranchCountry(country);
        String id = shard.newId();
        String quote = shard.newId();
        return shard.write(db -> {
            db.update("""
                    INSERT INTO booking.price_quote(id, customer_id, membership_tier, provider_id, branch_id,
                        room_id, check_in, check_out, room_quantity, adults, children, nightly_price,
                        subtotal, discount_amount, total, currency, expires_at, consumed_at)
                    VALUES (?, ?, 'PREMIUM', ?, ?, ?, '2026-12-01', '2026-12-02', 1, 2, 0, 1005,
                        1005, 0, 1005, 'USD', now(), now())
                    """, quote, customer, hotel, country.equals("US") ? us : ca, UUID.randomUUID());
            db.update("""
                    INSERT INTO booking.booking (id, quote_id, request_id, request_hash, customer_id,
                        customer_email, customer_phone, customer_country, provider_id, branch_id, room_id,
                        provider_name, branch_name, branch_address, room_name, check_in, check_out,
                        room_quantity, adults, children, total_paid, discount_amount, currency,
                        payment_reference, payer_order_id, payer_paypal_account_id, created_at)
                    SELECT ?, id, id, 'hash', customer_id, 'owner@example.org', '+12125550123', 'CA',
                        provider_id, branch_id, room_id, 'Hotel', 'Original', 'Old St', 'Suite', check_in, check_out,
                        room_quantity, adults, children, total, discount_amount, currency, id, 'order', 'private', ?
                    FROM booking.price_quote WHERE id = ?
                    """, id, Timestamp.from(Instant.parse("2026-12-01T12:00:00.123456Z").plusSeconds(seconds)), quote);
            return id;
        });
    }

    private MockHttpServletRequestBuilder cp(String path, String id) {
        return get("/partner/v1/" + path, id).header("Authorization", cpAuthorization());
    }

    private MockHttpServletRequestBuilder list(String customer) {
        return cp("customers/{id}/bookings", customer);
    }

    @Test
    void bothRoutesRequireServiceAuthorization() throws Exception {
        for (String path : List.of("/partner/v1/bookings/abc", "/partner/v1/customers/test/bookings")) {
            mvc.perform(get(path)).andExpect(status().isUnauthorized());
            mvc.perform(get(path).with(user("staff"))).andExpect(status().isForbidden());
        }
    }

    @Test
    void wrongOwnerAndMissingBookingHaveTheSameError() throws Exception {
        String id = seed("CA", owner, provider, 0);
        for (String key : List.of(id, router.forId(id).newId(), "malformed")) {
            mvc.perform(cp("bookings/{id}", key).param("customerId", "another"))
                    .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("BOOKING_NOT_FOUND"))
                    .andExpect(jsonPath("$.correlationId").isNotEmpty()).andExpect(jsonPath("$.customerEmail").doesNotExist());
        }
        mvc.perform(cp("bookings/{id}", id)).andExpect(status().isBadRequest());
        mvc.perform(list("nobody")).andExpect(status().isOk()).andExpect(jsonPath("$.bookings").isEmpty())
                .andExpect(jsonPath("$.nextCursor").value(nullValue()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"US", "CA"})
    void readsStoredSaleAndCurrentLocation(String country) throws Exception {
        String id = seed(country, owner, provider, 0);
        mvc.perform(cp("bookings/{id}", id).param("customerId", owner)).andExpect(status().isOk())
                .andExpect(jsonPath("$.bookingId").value(id)).andExpect(jsonPath("$.countryCode").value(country))
                .andExpect(jsonPath("$.city").value("City " + (country.equals("US") ? us : ca)))
                .andExpect(jsonPath("$.branchName").value("Original")).andExpect(jsonPath("$.branchAddress").value("Old St"))
                .andExpect(jsonPath("$.membershipTier").value("PREMIUM")).andExpect(jsonPath("$.totalPaid.amount").value(10.05))
                .andExpect(jsonPath("$.totalPaid.currency").value("USD")).andExpect(jsonPath("$.paymentStatus").value("CAPTURED"))
                .andExpect(jsonPath("$.bookingStatus").value("PENDING_RECEPTIONIST"))
                .andExpect(jsonPath("$.returnPayoutReference").value(nullValue()))
                .andExpect(jsonPath("$.payerPaypalAccountId").doesNotExist())
                .andExpect(jsonPath("$.requestHash").doesNotExist());
    }

    @Test
    void latestPayoutAndArchivedReservationRemainVisible() throws Exception {
        String id = seed("CA", owner, provider, 0);
        var shard = router.forId(id);
        String latest = shard.newId();
        shard.write(db -> {
            db.update("""
                    UPDATE booking.booking SET workflow_archived_at = now(), version = 4,
                    status = 'CANCELLED', cancelled_by = 'CUSTOMER' WHERE id = ?
                    """, id);
            for (int attempt : List.of(2, 1)) {
                db.update("""
                        INSERT INTO booking.return_payout(id, quote_id, booking_id, payment_reference,
                            attempt_no, amount, currency, payer_paypal_account_id, status, failure_cause)
                        SELECT ?, quote_id, id, payment_reference, ?, total_paid, currency, payer_paypal_account_id, ?, ?
                        FROM booking.booking WHERE id = ?
                        """, attempt == 2 ? latest : shard.newId(), attempt, attempt == 2 ? "SUCCEEDED" : "FAILED",
                        attempt == 2 ? null : "old failure", id);
            }
            return null;
        });
        var detail = mvc.perform(cp("bookings/{id}", id).param("customerId", owner))
                .andExpect(status().isOk()).andExpect(jsonPath("$.returnPayoutReference").value(latest))
                .andExpect(jsonPath("$.returnPayoutStatus").value("SUCCEEDED"))
                .andExpect(jsonPath("$.failureCause").value(nullValue())).andExpect(jsonPath("$.version").value(4))
                .andExpect(jsonPath("$.bookingStatus").value("CANCELLED")).andReturn().getResponse().getContentAsString();
        mvc.perform(list(owner)).andExpect(status().isOk()).andExpect(content().json(
                "{\"bookings\":[" + detail + "],\"nextCursor\":null}"));
    }

    @Test
    void seeksAcrossTiedDatesWithoutLeakingAnotherCustomerOrProvider() throws Exception {
        seed("US", "other", provider, 8);
        seed("CA", owner, UUID.randomUUID(), 7);
        String newest = seed("CA", owner, provider, 5);
        String tieUs = seed("US", owner, provider, 4);
        String tieCa = seed("CA", owner, provider, 4);
        String filter = provider.toString();
        var first = mvc.perform(list(owner).param("limit", "2").param("providerId", filter))
                .andExpect(status().isOk()).andExpect(jsonPath("$.bookings.length()").value(2))
                .andExpect(jsonPath("$.bookings[0].bookingId").value(newest))
                .andExpect(jsonPath("$.bookings[1].bookingId").value(tieUs)).andReturn().getResponse();
        String cursor = json.readTree(first.getContentAsString()).get("nextCursor").asText();
        seed("US", owner, provider, 10);
        mvc.perform(list(owner).param("cursor", cursor).param("providerId", filter))
                .andExpect(status().isOk()).andExpect(jsonPath("$.bookings.length()").value(1))
                .andExpect(jsonPath("$.bookings[0].bookingId").value(tieCa))
                .andExpect(jsonPath("$.nextCursor").value(nullValue()));
        mvc.perform(list("other").param("cursor", cursor).param("providerId", filter)).andExpect(status().isBadRequest());
        mvc.perform(list(owner).param("cursor", cursor)).andExpect(status().isBadRequest());
    }

    @Test
    void defaultsToTwentyAndRejectsInvalidPaging() throws Exception {
        for (int i = 0; i < 21; i++) seed("US", owner, provider, i);
        mvc.perform(list(owner)).andExpect(status().isOk()).andExpect(jsonPath("$.bookings.length()").value(20))
                .andExpect(jsonPath("$.nextCursor").isNotEmpty());
        for (String limit : List.of("0", "-1", "x")) {
            mvc.perform(list(owner).param("limit", limit)).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        }
        mvc.perform(list(owner).param("cursor", "broken")).andExpect(status().isBadRequest());
    }

    @Test
    void receptionistWorklistOrdersBothShardsAndArchiveKeepsCustomerHistory() throws Exception {
        String older = seed("CA", owner, provider, 0);
        String newer = seed("US", owner, provider, 10);
        seed("CA", owner, UUID.randomUUID(), 20);
        var receptionist = user(provider.toString()).roles("RECEPTIONIST");
        mvc.perform(get("/api/v1/bookings").with(receptionist)).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2)).andExpect(jsonPath("$[0].booking.id").value(newer))
                .andExpect(jsonPath("$[1].tab").value("WAITING"));
        var archive = org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .post("/api/v1/bookings/{id}/archive", older).with(receptionist)
                .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf());
        mvc.perform(archive).andExpect(status().isConflict());
        router.forId(older).write(db -> db.update("UPDATE booking.booking SET status='CANCELLED' WHERE id=?", older));
        mvc.perform(archive).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/bookings").with(receptionist)).andExpect(jsonPath("$[1].tab").value("ARCHIVED"));
        mvc.perform(cp("bookings/{id}", older).param("customerId", owner)).andExpect(status().isOk());
    }

    @ParameterizedTest
    @CsvSource({"APPROVE, 10", "DECLINE, 10", "DECLINE, 0", "DECLINE, -1"})
    void receptionistDecisionAndNoticeAreIdempotentAndOwnerScoped(String decision, int daysUntilCheckIn) throws Exception {
        String id = seed("CA", owner, provider, 0);
        var checkIn = java.time.LocalDate.now(java.time.ZoneId.of("America/Toronto")).plusDays(daysUntilCheckIn);
        router.forId(id).write(db -> db.update("""
                UPDATE booking.booking SET check_in = ?, check_out = ? WHERE id = ?
                """, checkIn, checkIn.plusDays(2), id));
        String path = "/api/v1/bookings/" + id + "/decision";
        var post = org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(path)
                .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf())
                .contentType("application/json").content(json.writeValueAsBytes(java.util.Map.of("decision", decision)));
        mvc.perform(post.with(user(UUID.randomUUID().toString()).roles("RECEPTIONIST"))).andExpect(status().isNotFound());
        boolean decline = decision.equals("DECLINE");
        for (int attempt = 0; attempt < 2; attempt++) {
            mvc.perform(post.with(user(provider.toString()).roles("RECEPTIONIST")))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.version").value(2))
                    .andExpect(jsonPath("$.bookingStatus").value(decline ? "CANCELLED" : "CONFIRMED"));
        }
        router.forId(id).read(db -> {
            var notice = db.queryForObject("SELECT payload->'booking'->>'bookingId' FROM booking.outgoing_message WHERE booking_id=?",
                    String.class, id);
            org.assertj.core.api.Assertions.assertThat(notice).isEqualTo(id);
            var times = db.queryForMap("""
                    SELECT payload->'booking'->>'createdAt' AS created, payload->'booking'->>'updatedAt' AS updated,
                           payload->>'occurredAt' AS occurred FROM booking.outgoing_message WHERE booking_id=?
                    """, id);
            for (var value : times.values()) {
                org.assertj.core.api.Assertions.assertThat((String) value)
                        .matches("[0-9-]+T[0-9:]+([.][0-9]{1,3})?Z");
            }
            org.assertj.core.api.Assertions.assertThat(times.get("created")).isEqualTo("2026-12-01T12:00:00.123Z");
            org.assertj.core.api.Assertions.assertThat(db.queryForObject(
                    "SELECT count(*) FROM booking.return_payout WHERE booking_id=?", Integer.class, id))
                    .isEqualTo(decline ? 1 : 0);
            return null;
        });
    }
}
