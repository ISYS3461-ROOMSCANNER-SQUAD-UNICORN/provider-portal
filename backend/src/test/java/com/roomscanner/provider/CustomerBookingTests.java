package com.roomscanner.provider;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.roomscanner.provider.booking.internal.repository.BookingShardRouter;
import com.roomscanner.provider.property.RoomsInUse;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
    @Autowired RoomsInUse rooms;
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

    /** A booking whose check-in is this many days after today at the property. */
    private String stay(String country, String status, int daysUntilCheckIn, String zone) {
        String id = seed(country, owner, provider, 0);
        main.update("UPDATE city SET time_zone = ? WHERE id = ?", zone, country.equals("US") ? us : ca);
        var checkIn = LocalDate.now(ZoneId.of(zone)).plusDays(daysUntilCheckIn);
        router.forId(id).write(db -> db.update(
                "UPDATE booking.booking SET status = ?, check_in = ?, check_out = ? WHERE id = ?",
                status, checkIn, checkIn.plusDays(2), id));
        return id;
    }

    private MockHttpServletRequestBuilder cancel(String id, String customer, String requestId, String reason) throws Exception {
        var body = new java.util.HashMap<String, String>();
        body.put("customerId", customer);
        body.put("requestId", requestId);
        body.put("reason", reason);
        return post("/partner/v1/bookings/{id}/cancellation-requests", id).header("Authorization", cpAuthorization())
                .contentType("application/json").content(json.writeValueAsBytes(body));
    }

    private int count(String table, String id) {
        return router.forId(id).read(db -> db.queryForObject(
                "SELECT count(*) FROM booking." + table + " WHERE booking_id = ?", Integer.class, id));
    }

    @ParameterizedTest
    @CsvSource({"US, PENDING", "CA, CONFIRMED"})
    void customerCancelSavesTheRefundAndNoticeAndFreesTheRoom(String country, String status) throws Exception {
        String id = stay(country, status, 1, "America/New_York");
        var row = router.forId(id).read(db -> db.queryForMap(
                "SELECT room_id, check_in, check_out, payment_reference FROM booking.booking WHERE id = ?", id));
        var room = (UUID) row.get("room_id");
        var from = ((java.sql.Date) row.get("check_in")).toLocalDate();
        var to = ((java.sql.Date) row.get("check_out")).toLocalDate();
        assertThat(rooms.freeRooms(country, room, from, to, 1)).isZero();

        mvc.perform(cancel(id, owner, id, "Change of plans")).andExpect(status().isOk())
                .andExpect(jsonPath("$.bookingId").value(id))
                .andExpect(jsonPath("$.bookingStatus").value("CANCELLED"))
                .andExpect(jsonPath("$.cancelledBy").value("CUSTOMER"))
                .andExpect(jsonPath("$.paymentStatus").value("CAPTURED"))
                .andExpect(jsonPath("$.returnPayoutStatus").value("PENDING"))
                .andExpect(jsonPath("$.version").value(2));

        assertThat(rooms.freeRooms(country, room, from, to, 1)).isEqualTo(1);
        router.forId(id).read(db -> {
            assertThat(db.queryForMap("""
                    SELECT p.amount = b.total_paid AS full_amount, p.payment_reference = b.payment_reference AS same_payment,
                           p.payer_paypal_account_id AS payer, p.attempt_no, b.cancel_reason
                    FROM booking.return_payout p JOIN booking.booking b ON b.id = p.booking_id WHERE b.id = ?
                    """, id)).containsEntry("full_amount", true).containsEntry("same_payment", true)
                    .containsEntry("payer", "private").containsEntry("attempt_no", 1)
                    .containsEntry("cancel_reason", "Change of plans");
            assertThat(db.queryForMap("""
                    SELECT n.type, n.payload->'booking'->>'cancelledBy' AS by, n.payload->'booking'->>'version' AS version,
                           n.payload->'booking'->>'returnPayoutReference' = p.id AS same_payout
                    FROM booking.outgoing_message n JOIN booking.return_payout p USING (booking_id) WHERE booking_id = ?
                    """, id)).containsEntry("type", "BOOKING_CANCELLED").containsEntry("by", "CUSTOMER")
                    .containsEntry("version", "2").containsEntry("same_payout", true);
            return null;
        });
    }

    @Test
    void repeatedCancelGivesTheSameAnswerAndDifferentDetailsConflict() throws Exception {
        String id = stay("US", "CONFIRMED", 5, "America/New_York");
        String other = stay("US", "CONFIRMED", 5, "America/New_York");
        String request = "cancel-" + id;
        String first = mvc.perform(cancel(id, owner, request, null)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        // Even after check-in, a repeat still gets the saved result.
        router.forId(id).write(db -> db.update("UPDATE booking.booking SET check_in = check_in - 30 WHERE id = ?", id));
        var repeat = json.readTree(mvc.perform(cancel(id, owner, request, null)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        ((com.fasterxml.jackson.databind.node.ObjectNode) repeat).set("checkIn", json.readTree(first).get("checkIn"));
        assertThat(repeat).isEqualTo(json.readTree(first));

        mvc.perform(cancel(id, owner, request, "Now with a reason")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_REQUEST_CONFLICT"));
        mvc.perform(cancel(other, owner, request, null)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_REQUEST_CONFLICT"));
        mvc.perform(cancel(id, owner, "another-" + id, null)).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("BOOKING_NOT_CANCELLABLE"));
        assertThat(count("return_payout", id)).isEqualTo(1);
        assertThat(count("outgoing_message", id)).isEqualTo(1);
        assertThat(count("return_payout", other)).isZero();
    }

    // At any moment it is at least one day later in Kiritimati (+14) than at -12.
    @Test
    void lastDayToCancelFollowsThePropertysCalendar() throws Exception {
        var todayInKiritimati = LocalDate.now(ZoneId.of("Pacific/Kiritimati"));
        for (String zone : List.of("Pacific/Kiritimati", "Etc/GMT+12")) {
            String id = stay("US", "CONFIRMED", 0, zone);
            router.forId(id).write(db -> db.update("UPDATE booking.booking SET check_in = ?, check_out = ? WHERE id = ?",
                    todayInKiritimati, todayInKiritimati.plusDays(1), id));
            boolean late = zone.equals("Pacific/Kiritimati");
            mvc.perform(cancel(id, owner, id, null)).andExpect(status().is(late ? 422 : 200));
            assertThat(count("return_payout", id)).isEqualTo(late ? 0 : 1);
            assertThat(count("outgoing_message", id)).isEqualTo(late ? 0 : 1);
        }
        String yesterday = stay("CA", "PENDING", -1, "America/Toronto");
        mvc.perform(cancel(yesterday, owner, yesterday, null)).andExpect(status().isUnprocessableEntity());
    }

    @Test
    void cancelChecksTheOwnerThePassAndTheBody() throws Exception {
        String id = stay("US", "CONFIRMED", 5, "America/New_York");
        for (String unknown : List.of(router.forBranchCountry("US").newId(), "not-an-id")) {
            mvc.perform(cancel(unknown, owner, "r-" + id, null)).andExpect(status().isNotFound());
        }
        mvc.perform(cancel(id, "someone-else", "r-" + id, null)).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("BOOKING_NOT_FOUND"));
        mvc.perform(cancel(id, owner, " ", null)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        mvc.perform(post("/partner/v1/bookings/{id}/cancellation-requests", id)
                .contentType("application/json").content("{}")).andExpect(status().isUnauthorized());
        assertThat(count("return_payout", id)).isZero();
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void twoCancelsAtTheSameMomentPayBackOnce(boolean sameRequest) throws Exception {
        String id = stay("US", "CONFIRMED", 5, "America/New_York");
        var start = new java.util.concurrent.CountDownLatch(1);
        try (var threads = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            var answers = java.util.stream.IntStream.range(0, 2).mapToObj(i -> threads.submit(() -> {
                start.await();
                return mvc.perform(cancel(id, owner, sameRequest ? id : id + i, null)).andReturn().getResponse().getStatus();
            })).toList();
            start.countDown();
            assertThat(List.of(answers.get(0).get(), answers.get(1).get()))
                    .containsExactlyInAnyOrder(200, sameRequest ? 200 : 422);
        }
        assertThat(count("return_payout", id)).isEqualTo(1);
        assertThat(count("outgoing_message", id)).isEqualTo(1);
    }

    @ParameterizedTest
    @CsvSource({"CONFIRMED, 1, 200", "CONFIRMED, 0, 422", "PENDING, 1, 409"})
    void receptionistCancelsApprovedBookingsOnlyBeforeCheckIn(String before, int days, int expected) throws Exception {
        String id = stay("CA", before, days, "America/Toronto");
        for (int attempt = 0; attempt < 2; attempt++) {
            mvc.perform(post("/api/v1/bookings/{id}/decision", id).with(csrf())
                    .with(user(provider.toString()).roles("RECEPTIONIST"))
                    .contentType("application/json").content("{\"decision\":\"CANCEL\"}"))
                    .andExpect(status().is(expected));
        }
        assertThat(count("return_payout", id)).isEqualTo(expected == 200 ? 1 : 0);
        String by = router.forId(id).read(db -> db.queryForObject(
                "SELECT cancelled_by FROM booking.booking WHERE id = ?", String.class, id));
        assertThat(by).isEqualTo(expected == 200 ? "RECEPTIONIST" : null);
    }
}
