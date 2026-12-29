package com.roomscanner.provider;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import com.jayway.jsonpath.JsonPath;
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

    private void addImage(UUID room, String key, int order) {
        main.update("INSERT INTO room_image (id, room_id, file_path, sort_order) VALUES (?, ?, ?, ?)",
                UUID.randomUUID(), room, key, order);
    }
}
