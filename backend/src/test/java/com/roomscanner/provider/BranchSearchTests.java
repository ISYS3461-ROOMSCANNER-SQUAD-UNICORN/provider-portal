package com.roomscanner.provider;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import com.roomscanner.provider.property.BranchSearchRequest;
import com.roomscanner.provider.property.PropertyApi;
import com.roomscanner.provider.property.BranchSearchSummary;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@Import(TestInfrastructure.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@Transactional // each test's rows are rolled back afterwards
class BranchSearchTests {
    @Autowired PropertyApi property;
    @Autowired @Qualifier("mainJdbcTemplate") JdbcTemplate main;

    @Test
    void returnsOneResultPerBranchInTheCity() {
        UUID boston = addCity("US", "Boston");
        UUID toronto = addCity("CA", "Toronto");
        UUID backBay = addBranch(boston, "Back Bay");
        addRoom(backBay, 12000, 3, true);
        addRoom(backBay, 9000, 2, true);
        addRoom(addBranch(toronto, "Downtown"), 5000, 1, true);

        var results = property.searchBranches(searchCity("boston", "US"));

        assertThat(results).hasSize(1);
        assertThat(results.get(0).branchName()).isEqualTo("Back Bay");
        assertThat(results.get(0).startingPriceCents()).isEqualTo(9000);
        assertThat(results.get(0).availableRoomQuantity()).isEqualTo(5);
    }

    @Test
    void hidesRoomsThatCannotBeBooked() {
        UUID branch = addBranch(addCity("US", "Boston"), "Back Bay");
        addRoom(branch, 12000, 3, false);

        assertThat(property.searchBranches(searchCity("Boston", "US"))).isEmpty();
    }

    private BranchSearchRequest searchCity(String city, String country) {
        return new BranchSearchRequest(city, country, null, List.of(), List.of(), List.of(), 0, 20);
    }

    private UUID addCity(String country, String name) {
        UUID id = UUID.randomUUID();
        main.update("INSERT INTO city (id, country_code, name, time_zone) VALUES (?, ?, ?, 'America/New_York')",
                id, country, name);
        return id;
    }

    private UUID addBranch(UUID cityId, String name) {
        UUID id = UUID.randomUUID();
        main.update("INSERT INTO branch (id, provider_id, name, address, city_id) VALUES (?, ?, ?, '100 Example Street', ?)",
                id, UUID.randomUUID(), name, cityId);
        return id;
    }

    private void addRoom(UUID branchId, int priceCents, int quantity, boolean bookable) {
        main.update("""
                INSERT INTO room_listing (id, branch_id, name, bed_type, quantity, capacity,
                                          price_per_night, currency, provider_category, provider_bookable)
                VALUES (?, ?, 'Standard room', 'DOUBLE_BED', ?, 2, ?, 'USD', 'HOTEL', ?)
                """, UUID.randomUUID(), branchId, quantity, priceCents, bookable);
    }
        @Test
    void valuesInsideOneFilterAreCombinedWithOr() {
        UUID boston = addCity("US", "Boston");
        addRoom(addBranch(boston, "Wifi"), "HOTEL", "DOUBLE_BED", "", "FREE_WIFI");
        addRoom(addBranch(boston, "Kitchen"), "HOTEL", "DOUBLE_BED", "", "KITCHEN");
        addRoom(addBranch(boston, "Pets"), "HOTEL", "DOUBLE_BED", "", "PETS_ALLOWED");

        assertThat(namesFor(null, List.of(), List.of(), List.of("FREE_WIFI", "KITCHEN")))
                .containsExactlyInAnyOrder("Wifi", "Kitchen");
    }

    @Test
    void differentFiltersAreCombinedWithAnd() {
        UUID boston = addCity("US", "Boston");
        addRoom(addBranch(boston, "Match"), "HOTEL", "DOUBLE_BED", "", "FREE_WIFI");
        addRoom(addBranch(boston, "Wrong type"), "RESORT", "DOUBLE_BED", "", "FREE_WIFI");
        addRoom(addBranch(boston, "Wrong bed"), "HOTEL", "BUNK_BED", "", "FREE_WIFI");
        addRoom(addBranch(boston, "No wifi"), "HOTEL", "DOUBLE_BED", "");

        assertThat(namesFor(null, List.of("HOTEL"), List.of("DOUBLE_BED"), List.of("FREE_WIFI")))
                .containsExactly("Match");
    }

    @Test
    void keywordIgnoresCaseAndIsCombinedWithFilters() {
        UUID boston = addCity("US", "Boston");
        addRoom(addBranch(boston, "Match"), "HOTEL", "DOUBLE_BED", "Ocean View Free WiFi");
        addRoom(addBranch(boston, "Wrong type"), "RESORT", "DOUBLE_BED", "Ocean View Free WiFi");
        addRoom(addBranch(boston, "Wrong word"), "HOTEL", "DOUBLE_BED", "Garden View");

        assertThat(namesFor("OCEAN wifi", List.of("HOTEL"), List.of(), List.of()))
                .containsExactly("Match");
    }

    @Test
    void roomWithTwoMatchingServicesIsCountedOnce() {
        UUID branch = addBranch(addCity("US", "Boston"), "Back Bay");
        addRoom(branch, "HOTEL", "DOUBLE_BED", "", "FREE_WIFI", "KITCHEN");

        var results = property.searchBranches(new BranchSearchRequest("Boston", "US", null,
                List.of(), List.of(), List.of("FREE_WIFI", "KITCHEN"), 0, 20));

        assertThat(results.get(0).availableRoomQuantity()).isEqualTo(2);
    }

    private List<String> namesFor(String keyword, List<String> types, List<String> beds, List<String> services) {
        return property.searchBranches(new BranchSearchRequest("Boston", "US", keyword, types, beds, services, 0, 20))
                .stream().map(BranchSearchSummary::branchName).toList();
    }

    private void addRoom(UUID branchId, String category, String bedType, String searchWords, String... amenities) {
        UUID id = UUID.randomUUID();
        main.update("""
                INSERT INTO room_listing (id, branch_id, name, bed_type, quantity, capacity, price_per_night,
                                          currency, provider_category, provider_bookable, search_text)
                VALUES (?, ?, 'Standard room', ?, 2, 2, 10000, 'USD', ?, true, to_tsvector('simple', ?))
                """, id, branchId, bedType, category, searchWords);
        for (String amenity : amenities) {
            main.update("INSERT INTO room_amenity (room_id, amenity_code) VALUES (?, ?)", id, amenity);
        }
    }
        @Test
    void listsServicesAndBedTypesOfMatchingRoomsOnly() {
        UUID branch = addBranch(addCity("US", "Boston"), "Back Bay");
        addRoom(branch, "HOTEL", "DOUBLE_BED", "ocean", "FREE_WIFI", "KITCHEN");
        addRoom(branch, "HOTEL", "SINGLE_TWIN_BED", "ocean", "FREE_WIFI");
        addRoom(branch, "HOTEL", "BUNK_BED", "garden", "PETS_ALLOWED");

        var results = property.searchBranches(new BranchSearchRequest("Boston", "US", "ocean",
                List.of(), List.of(), List.of(), 0, 20));

        assertThat(results).hasSize(1);
        assertThat(results.get(0).amenities()).containsExactly("FREE_WIFI", "KITCHEN");
        assertThat(results.get(0).bedTypes()).containsExactly("DOUBLE_BED", "SINGLE_TWIN_BED");
    }

    @Test
    void roomsWithoutServicesGiveAnEmptyList() {
        UUID branch = addBranch(addCity("US", "Boston"), "Back Bay");
        addRoom(branch, "HOTEL", "DOUBLE_BED", "");

        var results = property.searchBranches(searchCity("Boston", "US"));

        assertThat(results.get(0).amenities()).isEmpty();
        assertThat(results.get(0).bedTypes()).containsExactly("DOUBLE_BED");
    }
}