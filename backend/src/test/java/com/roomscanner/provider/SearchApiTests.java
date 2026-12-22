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
import com.roomscanner.provider.search.InvalidCursorException;
import com.roomscanner.provider.search.ProviderSummary;
import com.roomscanner.provider.search.SearchApi;
import com.roomscanner.provider.search.SearchProvidersRequest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Import(TestInfrastructure.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@Transactional // each test's rows are rolled back afterwards
class SearchApiTests {
    @Autowired SearchApi search;
    @Autowired @Qualifier("mainJdbcTemplate") JdbcTemplate main;

    @Test
    void cursorLoadsEveryBranchOnceAndStopsOnTheLastPage() {
        addBostonBranches("A", "B", "C");

        var first = search.searchProviders(page(null, 2));
        var second = search.searchProviders(page(first.nextCursor(), 2));

        assertThat(first.providers()).hasSize(2);
        assertThat(first.nextCursor()).isNotNull();
        assertThat(second.providers()).hasSize(1);
        assertThat(second.nextCursor()).isNull();
        assertThat(List.of(first.providers().get(0), first.providers().get(1), second.providers().get(0)))
                .extracting(ProviderSummary::branchName).containsExactlyInAnyOrder("A", "B", "C");
    }

    @Test
    void exactlyFullPageHasNoNextCursor() {
        addBostonBranches("A", "B");

        assertThat(search.searchProviders(page(null, 2)).nextCursor()).isNull();
    }

    @Test
    void returnsTwentyResultsWhenLimitIsMissing() {
        String[] names = new String[21];
        for (int i = 0; i < names.length; i++) names[i] = "Branch " + i;
        addBostonBranches(names);

        assertThat(search.searchProviders(page(null, null)).providers()).hasSize(20);
    }

    @Test
    void convertsCentsToDollars() {
        addBostonBranches("A");

        var price = search.searchProviders(page(null, 20)).providers().get(0).startingPricePerNight();

        assertThat(price.amount()).isEqualTo("120.00");
        assertThat(price.currency()).isEqualTo("USD");
    }

    @Test
    void rejectsCursorWeDidNotCreate() {
        assertThatThrownBy(() -> search.searchProviders(page("not-a-cursor!", 20)))
                .isInstanceOf(InvalidCursorException.class);
    }

    private SearchProvidersRequest page(String cursor, Integer limit) {
        return new SearchProvidersRequest("Boston", "US", null, null, null, null, null, null, cursor, limit);
    }

    private void addBostonBranches(String... names) {
        UUID city = UUID.randomUUID();
        main.update("INSERT INTO city (id, country_code, name, time_zone) VALUES (?, 'US', 'Boston', 'America/New_York')", city);
        for (String name : names) {
            UUID branch = UUID.randomUUID();
            main.update("INSERT INTO branch (id, provider_id, name, address, city_id) VALUES (?, ?, ?, '100 Example Street', ?)",
                    branch, UUID.randomUUID(), name, city);
            main.update("""
                    INSERT INTO room_listing (id, branch_id, name, bed_type, quantity, capacity,
                                              price_per_night, currency, provider_category, provider_bookable)
                    VALUES (?, ?, 'Standard room', 'DOUBLE_BED', 2, 2, 12000, 'USD', 'HOTEL', true)
                    """, UUID.randomUUID(), branch);
        }
    }
}