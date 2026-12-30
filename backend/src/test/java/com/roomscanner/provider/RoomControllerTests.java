package com.roomscanner.provider;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import com.jayway.jsonpath.JsonPath;
import com.roomscanner.provider.booking.internal.repository.BookingShardRouter;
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
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** SEARCH-02 and SEARCH-03. PartnerSecurityTests checks CP's pass. */
@SpringBootTest(properties = "app.storage.public-url=https://images.example.com/")
@AutoConfigureMockMvc(addFilters = false)
@ActiveProfiles("test")
@Import(TestInfrastructure.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@Transactional // each test's rows are rolled back afterwards
class RoomControllerTests {
    @Autowired MockMvc mvc;
    @Autowired @Qualifier("mainJdbcTemplate") JdbcTemplate main;
    @Autowired BookingShardRouter bookings; // its rows stay, but every room ID here is new
    private final UUID provider = UUID.randomUUID();
    private final UUID city = UUID.randomUUID();
    private UUID branch;

    @BeforeEach
    void addBranch() {
        main.update("INSERT INTO city (id, country_code, name, time_zone) VALUES (?, 'US', 'Boston', 'America/New_York')", city);
        branch = newBranch();
    }

    @Test
    void branchRoomsHaveExactlyTheContractFields() throws Exception {
        UUID room = addRoom(branch, "Quiet room", true);
        addImage(room, "second.jpg", 1);
        addImage(room, "first.jpg", 0);
        main.update("INSERT INTO room_amenity (room_id, amenity_code) VALUES (?, 'KITCHEN'), (?, 'FREE_WIFI')", room, room);

        branchRooms("?checkIn=2027-03-10&checkOut=2027-03-12&limit=20").andExpect(status().isOk())
                .andExpect(content().json("""
                        {"rooms": [{"roomId": "%s", "roomName": "Deluxe Double", "bedType": "DOUBLE_BED",
                          "availableQuantity": 3, "pricePerNight": {"amount": 120.00, "currency": "USD"},
                          "imageUrls": ["https://images.example.com/first.jpg", "https://images.example.com/second.jpg"],
                          "amenities": ["FREE_WIFI", "KITCHEN"]}],
                         "nextCursor": null}
                        """.formatted(room), true));
    }

    @Test
    void roomDetailsHaveExactlyTheContractFields() throws Exception {
        UUID room = addRoom(branch, "Quiet room", true);

        room(room.toString(), "").andExpect(status().isOk()).andExpect(content().json("""
                {"roomId": "%s", "providerId": "%s", "city": "Boston", "branchAddress": "100 Example Street",
                 "description": "Quiet room", "roomName": "Deluxe Double", "bedType": "DOUBLE_BED",
                 "availableQuantity": 3, "pricePerNight": {"amount": 120.00, "currency": "USD"},
                 "imageUrls": [], "amenities": [], "discountPolicyId": null}
                """.formatted(room, provider), true));
    }

    @Test
    void missingDescriptionIsSentAsEmptyText() throws Exception {
        room(addRoom(branch, null, true).toString(), "").andExpect(jsonPath("$.description").value(""));
    }

    @Test
    void nextCursorLoadsTwentyMoreUntilNoneAreLeft() throws Exception {
        for (int i = 0; i < 45; i++) addRoom(branch, null, true);

        String first = body(branchRooms(""));
        String second = body(branchRooms("?cursor=" + cursor(first)));
        String third = body(branchRooms("?cursor=" + cursor(second)));

        assertThat(roomIds(first)).hasSize(20);
        assertThat(roomIds(second)).hasSize(20);
        assertThat(roomIds(third)).hasSize(5);
        assertThat(cursor(third)).isNull();
        List<String> all = new ArrayList<>(roomIds(first));
        all.addAll(roomIds(second));
        all.addAll(roomIds(third));
        assertThat(all).doesNotHaveDuplicates();
    }

    @Test
    void fullRoomsAreLeftOutBeforePaging() throws Exception {
        List<UUID> rooms = new ArrayList<>();
        for (int i = 0; i < 6; i++) rooms.add(addRoom(branch, null, true));
        rooms.sort(Comparator.comparing(UUID::toString)); // the order CP gets them in
        for (int full : new int[]{0, 1, 2, 5}) book("US", rooms.get(full), 3);
        String march = "?checkIn=2027-03-10&checkOut=2027-03-12&limit=1";

        String first = body(branchRooms(march));
        String second = body(branchRooms(march + "&cursor=" + cursor(first)));

        assertThat(roomIds(first)).containsExactly(rooms.get(3).toString());
        assertThat(roomIds(second)).containsExactly(rooms.get(4).toString());
        assertThat(cursor(second)).isNull(); // only a full room is left
        assertThat(roomIds(body(branchRooms("?checkIn=2027-03-12&checkOut=2027-03-13")))).hasSize(6);
        assertThat(roomIds(body(branchRooms("")))).hasSize(6);
    }

    @ParameterizedTest
    @ValueSource(strings = {"US", "CA"})
    void liveHoldLowersTheQuantityForItsNights(String country) throws Exception {
        main.update("UPDATE city SET country_code = ? WHERE id = ?", country, city);
        UUID room = addRoom(branch, null, true);
        hold(country, room, 1, "15 minutes");
        hold(country, room, 1, "-1 minute"); // expired, so it no longer counts

        expectQuantity(room, "?checkIn=2027-03-11&checkOut=2027-03-14", 2);
        expectQuantity(room, "?checkIn=2027-03-12&checkOut=2027-03-14", 3); // the leaving day is free
        expectQuantity(room, "", 3);
        branchRooms("?checkIn=2027-03-11&checkOut=2027-03-14")
                .andExpect(jsonPath("$.rooms[0].availableQuantity").value(2));
    }

    @Test
    void fullRoomStillOpensWithNoneAvailable() throws Exception {
        UUID room = addRoom(branch, null, true);
        book("US", room, 3);
        expectQuantity(room, "?checkIn=2027-03-10&checkOut=2027-03-12", 0);
    }

    @Test
    void neverShowsRoomsOfAnotherBranchOrRoomsThatCannotBeBooked() throws Exception {
        addRoom(newBranch(), null, true); // same provider, other branch
        UUID hidden = addRoom(branch, null, false);

        branchRooms("").andExpect(status().isOk())
                .andExpect(jsonPath("$.rooms").isEmpty()).andExpect(jsonPath("$.nextCursor").isEmpty());
        expectNotFound(room(hidden.toString(), ""));
    }

    @ParameterizedTest
    @ValueSource(strings = {"branch-03", "00000000-0000-0000-0000-00000000dead"})
    void unknownIdsAreNotFound(String id) throws Exception {
        expectNotFound(mvc.perform(get("/partner/v1/branches/" + id + "/rooms")));
        expectNotFound(room(id, ""));
    }

    @ParameterizedTest(name = "{1}")
    @CsvSource({
            "limit,    ?limit=0,                                  must be between 1 and 50",
            "limit,    ?limit=51,                                 must be between 1 and 50",
            "limit,    ?limit=many,                               is missing or has the wrong format",
            "cursor,   ?cursor=not-a-cursor!,                     is not valid",
            "checkIn,  ?checkIn=10/03/2027&checkOut=2027-03-12,   is missing or has the wrong format",
            "checkOut, ?checkIn=2027-03-10,                       must be sent together with checkIn",
            "checkOut, ?checkIn=2027-03-12&checkOut=2027-03-12,   must be after checkIn"})
    void badBranchRoomsInputNamesTheWrongField(String field, String query, String message) throws Exception {
        expectInvalid(branchRooms(query), field, message);
    }

    @ParameterizedTest(name = "{1}")
    @CsvSource({
            "checkOut, ?checkOut=2027-02-30&checkIn=2027-02-10,   is missing or has the wrong format",
            "checkIn,  ?checkOut=2027-03-10,                      must be sent together with checkOut",
            "checkOut, ?checkIn=2027-03-12&checkOut=2027-03-10,   must be after checkIn"})
    void badRoomDatesNameTheWrongField(String field, String query, String message) throws Exception {
        expectInvalid(room(addRoom(branch, null, true).toString(), query), field, message);
    }

    private static void expectInvalid(ResultActions result, String field, String message) throws Exception {
        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details[0].field").value(field))
                .andExpect(jsonPath("$.details[0].message").value(message));
    }

    private static void expectNotFound(ResultActions result) throws Exception {
        result.andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"))
                .andExpect(jsonPath("$.correlationId").isNotEmpty())
                .andExpect(jsonPath("$.details").doesNotExist());
    }

    private ResultActions branchRooms(String query) throws Exception {
        return mvc.perform(get("/partner/v1/branches/" + branch + "/rooms" + query));
    }

    private ResultActions room(String id, String query) throws Exception {
        return mvc.perform(get("/partner/v1/rooms/" + id + query));
    }

    private static String body(ResultActions result) throws Exception {
        return result.andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private static String cursor(String response) { return JsonPath.read(response, "$.nextCursor"); }

    private static List<String> roomIds(String response) { return JsonPath.read(response, "$.rooms[*].roomId"); }

    private UUID newBranch() {
        UUID id = UUID.randomUUID();
        main.update("INSERT INTO branch (id, provider_id, name, address, city_id) VALUES (?, ?, 'Back Bay', '100 Example Street', ?)",
                id, provider, city);
        return id;
    }

    private UUID addRoom(UUID branchId, String description, boolean bookable) {
        UUID id = UUID.randomUUID();
        main.update("""
                INSERT INTO room_listing (id, branch_id, name, bed_type, quantity, capacity, price_per_night,
                                          currency, description, provider_category, provider_bookable)
                VALUES (?, ?, 'Deluxe Double', 'DOUBLE_BED', 3, 2, 12000, 'USD', ?, 'HOTEL', ?)
                """, id, branchId, description, bookable);
        return id;
    }

    private void expectQuantity(UUID room, String query, int quantity) throws Exception {
        room(room.toString(), query).andExpect(status().isOk())
                .andExpect(jsonPath("$.availableQuantity").value(quantity));
    }

    /** Holds rooms for the nights of 10 and 11 March 2027. */
    private String hold(String country, UUID room, int rooms, String expiresIn) {
        var shard = bookings.forBranchCountry(country);
        String id = shard.newId();
        shard.write(db -> db.update("""
                INSERT INTO booking.price_quote (id, customer_id, membership_tier, provider_id, branch_id, room_id,
                    check_in, check_out, room_quantity, adults, children, nightly_price, subtotal,
                    discount_amount, total, currency, expires_at)
                VALUES (?, 'customer-1', 'STANDARD', ?, ?, ?, ?, ?, ?, 3, 0, 12000, 24000, 0, 24000, 'USD',
                    now() + ?::interval)
                """, id, provider, branch, room, LocalDate.of(2027, 3, 10), LocalDate.of(2027, 3, 12), rooms, expiresIn));
        return id;
    }

    /** A confirmed booking for the same nights, made from a used hold. */
    private void book(String country, UUID room, int rooms) {
        String quote = hold(country, room, rooms, "15 minutes");
        var shard = bookings.forBranchCountry(country);
        shard.write(db -> {
            db.update("UPDATE booking.price_quote SET consumed_at = now() WHERE id = ?", quote);
            return db.update("""
                    INSERT INTO booking.booking (id, quote_id, request_id, request_hash, customer_id,
                        customer_email, customer_phone, customer_country, provider_id, branch_id, room_id,
                        provider_name, branch_name, branch_address, room_name, check_in, check_out,
                        room_quantity, adults, children, total_paid, discount_amount, currency,
                        payment_reference, payer_order_id, payer_paypal_account_id, status)
                    SELECT ?, id, id, 'hash', customer_id, 'cp@example.org', '+12025550123', 'US',
                        provider_id, branch_id, room_id, 'Hotel', 'Back Bay', 'Address', 'Deluxe Double', check_in,
                        check_out, room_quantity, adults, children, total, discount_amount, currency, id, 'order',
                        'payer', 'CONFIRMED'
                    FROM booking.price_quote WHERE id = ?
                    """, shard.newId(), quote);
        });
    }

    private void addImage(UUID room, String key, int order) {
        main.update("INSERT INTO room_image (id, room_id, file_path, sort_order) VALUES (?, ?, ?, ?)",
                UUID.randomUUID(), room, key, order);
    }
}
