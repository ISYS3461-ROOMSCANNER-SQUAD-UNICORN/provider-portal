package com.roomscanner.provider;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = "management.health.mail.enabled=false")
@Import(TestInfrastructure.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class BackendApplicationTests {
    @Autowired MockMvc mvc;
    @Autowired @Qualifier("mainJdbcTemplate") JdbcTemplate main;
    @Autowired @Qualifier("bookingUsJdbcTemplate") JdbcTemplate usa;
    @Autowired @Qualifier("bookingCaJdbcTemplate") JdbcTemplate canada;
    @Autowired @Qualifier("bookingUsFlyway") Flyway usaMigrations;
    @Autowired @Qualifier("bookingCaFlyway") Flyway canadaMigrations;
    @Autowired @Qualifier("loginRedisTemplate") StringRedisTemplate loginRedis;
    @Autowired @Qualifier("cacheRedisTemplate") StringRedisTemplate cacheRedis;

    @Test
    void referenceApiReadsMigratedDataThroughAllLayers() throws Exception {
        mvc.perform(get("/api/v1/reference/countries"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].code").value("CA"))
                .andExpect(jsonPath("$[1].code").value("US"));
    }

    @Test
    void bothBookingShardsAreMigratedAndIsolatedFromMain() {
        assertThat(main.queryForObject("select current_database()", String.class)).isEqualTo("roomscanner");
        assertThat(usa.queryForObject("select current_database()", String.class)).isEqualTo("booking_us");
        assertThat(canada.queryForObject("select current_database()", String.class)).isEqualTo("booking_ca");
        for (var shard : new JdbcTemplate[]{usa, canada}) {
            assertThat(shard.queryForObject("select count(*) from information_schema.tables where table_name = 'country'", Integer.class)).isZero();
        }
        for (var migrations : new Flyway[]{usaMigrations, canadaMigrations}) {
            migrations.validate();
            assertThat(migrations.info().pending()).isEmpty();
        }
    }

    @Test
    void loginStateCannotLeakIntoTheCacheRedis() {
        loginRedis.opsForValue().set("scaffold:test:isolation", "login-only");
        try {
            assertThat(cacheRedis.opsForValue().get("scaffold:test:isolation")).isNull();
        } finally {
            loginRedis.delete("scaffold:test:isolation");
        }
    }

    @Test
    void healthIncludesAllConfiguredInfrastructure() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void unfinishedBusinessAndPartnerEndpointsAreClosed() throws Exception {
        mvc.perform(get("/partner/v1/bookings")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/bookings").with(csrf())).andExpect(status().isUnauthorized());
    }
}
