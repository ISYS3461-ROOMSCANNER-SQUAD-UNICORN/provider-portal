package com.roomscanner.provider;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import com.roomscanner.provider.property.RoomsChanged;
import com.roomscanner.provider.search.SearchApi;
import com.roomscanner.provider.search.SearchProvidersRequest;
import com.roomscanner.provider.search.SearchProvidersResponse;
import com.roomscanner.provider.search.internal.repository.SearchResultCache;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.GenericContainer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeout;

/** Not @Transactional: the cache is cleared after a real commit. */
@SpringBootTest(properties = "app.search.cache-ttl=60s")
@ActiveProfiles("test")
@Import(TestInfrastructure.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class SearchCacheTests {
    @Autowired SearchApi search;
    @Autowired SearchResultCache cache;
    @Autowired ApplicationEventPublisher events;
    @Autowired PlatformTransactionManager transactions;
    @Autowired @Qualifier("mainJdbcTemplate") JdbcTemplate main;
    @Autowired @Qualifier("cacheRedisTemplate") StringRedisTemplate redis;
    @Autowired @Qualifier("testCacheRedis") GenericContainer<?> redisContainer;
    private UUID boston;
    private UUID cambridge;

    @BeforeEach
    void addBranches() {
        boston = addBranch("US", "Boston");
        cambridge = addBranch("CA", "Cambridge");
    }

    @AfterEach
    void removeEverything() {
        main.update("DELETE FROM room_listing");
        main.update("DELETE FROM branch");
        main.update("DELETE FROM city");
        redis.delete(redis.keys("search:*"));
    }

    @Test
    void repeatedSearchIsAnsweredFromRedisForOneMinute() {
        var first = search.searchProviders(boston("wifi", "KITCHEN", "FREE_WIFI"));
        changePrice(boston, 5000); // nobody announced it, so a copy still shows the old price

        assertThat(search.searchProviders(boston("WIFI", "FREE_WIFI", "KITCHEN"))).isEqualTo(first);
        assertThat(redis.keys("search:page:*")).singleElement()
                .satisfies(key -> assertThat(redis.getExpire(key)).isBetween(1L, 60L));
    }

    @Test
    void cachedAnswerIsTheSameAsTheFirstOne() {
        var first = search.searchProviders(boston(null));

        assertThat(first.providers()).hasSize(1);
        assertThat(search.searchProviders(boston(null))).isEqualTo(first);
    }

    @Test
    void differentFiltersPagesAndCitiesAreKeptApart() {
        search.searchProviders(boston(null));

        assertThat(search.searchProviders(boston("nothing")).providers()).isEmpty();
        assertThat(search.searchProviders(new SearchProvidersRequest("Boston", "US", null, null, null, null,
                null, null, "MjA", null)).providers()).isEmpty(); // starts after 20 results
        assertThat(price(cambridge())).isEqualTo("120.00");
        assertThat(search.searchProviders(cambridge()).providers().get(0).city()).isEqualTo("Cambridge");
    }

    @Test
    void savedRoomChangeClearsItsCityOnly() {
        price(boston(null));
        price(cambridge());

        inTransaction(() -> {
            changePrice(boston, 5000);
            events.publishEvent(new RoomsChanged(boston));
        });
        changePrice(cambridge, 5000); // not announced

        assertThat(price(boston(null))).isEqualTo("50.00");
        assertThat(price(cambridge())).isEqualTo("120.00");
    }

    @Test
    void cacheIsClearedOnlyAfterTheCommit() {
        price(boston(null));

        inTransaction(() -> {
            events.publishEvent(new RoomsChanged(boston));
            assertThat(redis.hasKey("search:version:US:boston")).isTrue();
        });

        assertThat(redis.hasKey("search:version:US:boston")).isFalse();
    }

    @Test
    void searchThatWasRunningDuringTheChangeIsNotReused() {
        var old = new SearchProvidersResponse(List.of(), "old");
        var current = new SearchProvidersResponse(List.of(), "current");

        cache.get(boston(null), () -> {
            cache.clearCity("US", "Boston");
            return old;
        });

        assertThat(cache.get(boston(null), () -> current)).isEqualTo(current);
    }

    @Test
    void searchAndRoomChangesStillWorkWhenRedisDoesNotAnswer() {
        var docker = redisContainer.getDockerClient();
        docker.pauseContainerCmd(redisContainer.getContainerId()).exec();
        try {
            assertTimeout(Duration.ofSeconds(3), () -> {
                assertThat(price(boston(null))).isEqualTo("120.00");
                inTransaction(() -> events.publishEvent(new RoomsChanged(boston)));
            });
        } finally {
            docker.unpauseContainerCmd(redisContainer.getContainerId()).exec();
        }
    }

    private String price(SearchProvidersRequest request) {
        return search.searchProviders(request).providers().get(0).startingPricePerNight().amount().toString();
    }

    private static SearchProvidersRequest boston(String keyword, String... services) {
        return new SearchProvidersRequest("Boston", "US", keyword, null, null, List.of(services), null, null, null, null);
    }

    private static SearchProvidersRequest cambridge() {
        return new SearchProvidersRequest("Cambridge", "CA", null, null, null, null, null, null, null, null);
    }

    private void inTransaction(Runnable work) {
        new TransactionTemplate(transactions).executeWithoutResult(status -> work.run());
    }

    private void changePrice(UUID branch, int cents) {
        main.update("UPDATE room_listing SET price_per_night = ? WHERE branch_id = ?", cents, branch);
    }

    private UUID addBranch(String country, String cityName) {
        UUID city = UUID.randomUUID();
        UUID branch = UUID.randomUUID();
        main.update("INSERT INTO city (id, country_code, name, time_zone) VALUES (?, ?, ?, 'America/New_York')",
                city, country, cityName);
        main.update("INSERT INTO branch (id, provider_id, name, address, city_id) VALUES (?, ?, 'Back Bay', '100 Example Street', ?)",
                branch, UUID.randomUUID(), city);
        main.update("""
                INSERT INTO room_listing (id, branch_id, name, bed_type, quantity, capacity, price_per_night,
                                          currency, provider_category, provider_bookable)
                VALUES (?, ?, 'Standard room', 'DOUBLE_BED', 2, 2, 12000, 'USD', 'HOTEL', true)
                """, UUID.randomUUID(), branch);
        return branch;
    }
}
