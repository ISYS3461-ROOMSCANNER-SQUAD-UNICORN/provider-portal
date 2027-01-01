package com.roomscanner.provider;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import com.roomscanner.provider.property.BranchSearchRequest;
import com.roomscanner.provider.property.PropertyApi;
import com.roomscanner.provider.property.RoomsChanged;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Saves rooms the way the room form does, then searches for them the way CP does. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestInfrastructure.class)
@RecordApplicationEvents
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class RoomSearchWordsTests {
    private static final String BRANCHES = "/api/v1/properties/branches";

    @Autowired MockMvc mvc;
    @Autowired PropertyApi property;
    @Autowired ApplicationEvents events;
    @Autowired @Qualifier("mainJdbcTemplate") JdbcTemplate main;
    private final UUID provider = UUID.randomUUID();
    private final UUID city = UUID.randomUUID();
    private final UUID branch = UUID.randomUUID();

    @BeforeEach
    void addBranch() {
        main.update("""
                INSERT INTO provider_account(id, company_name, email, phone, country_of_residence, address, password_hash, status)
                VALUES (?, 'Seabreeze Group', ?, ?, 'US', 'Main St', 'fixture', 'ACTIVE')
                """, provider, provider + "@example.org", provider.toString());
        main.update("INSERT INTO city (id, country_code, name, time_zone) VALUES (?, 'US', 'Searchville', 'America/New_York')", city);
        main.update("INSERT INTO branch (id, provider_id, name, address, city_id) VALUES (?, ?, 'Harbor', '1 Main St', ?)",
                branch, provider, city);
    }

    @AfterEach
    void removeBranch() {
        main.update("DELETE FROM room_amenity WHERE room_id IN (SELECT id FROM room_listing WHERE branch_id = ?)", branch);
        main.update("DELETE FROM room_listing WHERE branch_id = ?", branch);
        main.update("DELETE FROM branch WHERE id = ?", branch);
        main.update("DELETE FROM city WHERE id = ?", city);
        main.update("DELETE FROM provider_account WHERE id = ?", provider);
    }

    @Test
    void aNewRoomIsFoundByItsNameBedAmenitiesBranchAndCompany() throws Exception {
        save(post(BRANCHES + "/" + branch + "/rooms"), room("Ocean suite", "\"FREE_WIFI\""));

        assertThat(finds("OCEAN single bed free wifi harbor seabreeze")).isTrue();
        assertThat(finds("ocean kitchen")).isFalse();
        assertThat(events.stream(RoomsChanged.class)).containsExactly(new RoomsChanged(branch));
    }

    @Test
    void editingARoomReplacesItsWords() throws Exception {
        save(post(BRANCHES + "/" + branch + "/rooms"), room("Ocean suite", "\"FREE_WIFI\""));

        save(put(BRANCHES + "/" + branch + "/rooms/" + roomId()), room("Garden suite", "\"KITCHEN\""));

        assertThat(finds("garden kitchen")).isTrue();
        assertThat(finds("ocean")).isFalse();
        assertThat(finds("wifi")).isFalse();
    }

    @Test
    void renamingTheBranchUpdatesItsRooms() throws Exception {
        save(post(BRANCHES + "/" + branch + "/rooms"), room("Ocean suite", ""));

        save(put(BRANCHES + "/" + branch), """
                {"name": "Lakeside", "address": "1 Main St", "cityId": "%s"}""".formatted(city));

        assertThat(finds("lakeside ocean")).isTrue();
        assertThat(finds("harbor")).isFalse();
    }

    @Test
    void findsTheExampleFromTheRequirements() throws Exception {
        save(post(BRANCHES + "/" + branch + "/rooms"), room("Ocean suite", "\"FREE_WIFI\""));
        main.update("UPDATE room_listing SET provider_category = 'HOMESTAY' WHERE branch_id = ?", branch); // the form can't yet (#169)
        save(put(BRANCHES + "/" + branch + "/rooms/" + roomId()), room("Ocean suite", "\"FREE_WIFI\""));

        assertThat(finds("Single Bed Free WiFi Homestay")).isTrue();
    }

    private void save(MockHttpServletRequestBuilder request, String body) throws Exception {
        mvc.perform(request.with(user(provider.toString()).roles("RECEPTIONIST")).with(csrf())
                .contentType("application/json").content(body)).andExpect(status().isNoContent());
    }

    private String room(String name, String amenities) {
        return """
                {"name": "%s", "bedType": "SINGLE_TWIN_BED", "pricePerNight": 10000, "quantity": 2, "capacity": 2,
                 "amenityCodes": [%s]}""".formatted(name, amenities);
    }

    private UUID roomId() {
        return main.queryForObject("SELECT id FROM room_listing WHERE branch_id = ?", UUID.class, branch);
    }

    private boolean finds(String words) {
        return !property.searchBranches(new BranchSearchRequest("Searchville", "US", words,
                List.of(), List.of(), List.of(), 0, 20)).isEmpty();
    }
}
