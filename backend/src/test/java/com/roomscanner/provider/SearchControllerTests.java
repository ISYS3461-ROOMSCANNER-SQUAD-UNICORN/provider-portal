package com.roomscanner.provider;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
// TODO #140 (CP integration): turn the filters back on and send a signed CP pass once the pass check exists.
@AutoConfigureMockMvc(addFilters = false) // security is step 5; these tests check input and JSON only
@ActiveProfiles("test")
@Import(TestInfrastructure.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@Transactional
class SearchControllerTests {
    @Autowired MockMvc mvc;
    @Autowired @Qualifier("mainJdbcTemplate") JdbcTemplate main;

    @Test
    void returnsTheContractShape() throws Exception {
        addBostonRoom();

        send("""
                {"city": "Boston", "country": "US", "providerTypes": ["HOTEL"],
                 "checkIn": "2027-03-10", "checkOut": "2027-03-12", "cursor": null, "limit": 20}
                """)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.providers.length()").value(1))
                .andExpect(jsonPath("$.providers[0].branchName").value("Back Bay"))
                .andExpect(jsonPath("$.providers[0].accommodationType").value("HOTEL"))
                .andExpect(jsonPath("$.providers[0].startingPricePerNight.amount").value(120.00))
                .andExpect(jsonPath("$.providers[0].startingPricePerNight.currency").value("USD"))
                .andExpect(jsonPath("$.providers[0].availableRoomQuantity").value(2))
                .andExpect(jsonPath("$.nextCursor").isEmpty());
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', quoteCharacter = '`', textBlock = """
            city            | {"country": "US"}
            country         | {"city": "Boston"}
            country         | {"city": "Boston", "country": "VN"}
            limit           | {"city": "Boston", "country": "US", "limit": 0}
            limit           | {"city": "Boston", "country": "US", "limit": 51}
            services[0]     | {"city": "Boston", "country": "US", "services": ["POOL"]}
            cursor          | {"city": "Boston", "country": "US", "cursor": "not-a-cursor!"}
            checkIn         | {"city": "Boston", "country": "US", "checkIn": "tomorrow"}
            checkOut        | {"city": "Boston", "country": "US", "checkIn": "2027-03-10"}
            checkOut        | {"city": "Boston", "country": "US", "checkIn": "2027-03-12", "checkOut": "2027-03-10"}
            body            | {broken
            """)
    void badInputNamesTheWrongField(String field, String json) throws Exception {
        send(json)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.correlationId").isNotEmpty())
                .andExpect(jsonPath("$.details[0].field").value(field))
                .andExpect(jsonPath("$.details[0].message").isNotEmpty());
    }

    private ResultActions send(String json) throws Exception {
        return mvc.perform(post("/partner/v1/providers/search").contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private void addBostonRoom() {
        UUID city = UUID.randomUUID();
        UUID branch = UUID.randomUUID();
        main.update("INSERT INTO city (id, country_code, name, time_zone) VALUES (?, 'US', 'Boston', 'America/New_York')", city);
        main.update("INSERT INTO branch (id, provider_id, name, address, city_id) VALUES (?, ?, 'Back Bay', '100 Example Street', ?)",
                branch, UUID.randomUUID(), city);
        main.update("""
                INSERT INTO room_listing (id, branch_id, name, bed_type, quantity, capacity,
                                          price_per_night, currency, provider_category, provider_bookable)
                VALUES (?, ?, 'Standard room', 'DOUBLE_BED', 2, 2, 12000, 'USD', 'HOTEL', true)
                """, UUID.randomUUID(), branch);
    }
}