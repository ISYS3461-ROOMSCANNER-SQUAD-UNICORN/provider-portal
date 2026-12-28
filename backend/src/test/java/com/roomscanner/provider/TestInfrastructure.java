package com.roomscanner.provider;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;

/** Eager property registration starts these Spring beans before datasource binding. */
@TestConfiguration(proxyBeanMethods = false)
public class TestInfrastructure {
    @Bean(initMethod = "start", destroyMethod = "stop")
    PostgreSQLContainer<?> testPostgres() {
        return new PostgreSQLContainer<>("postgres:16-alpine")
                .withDatabaseName("roomscanner").withInitScript("create-test-databases.sql");
    }

    @Bean(initMethod = "start", destroyMethod = "stop")
    GenericContainer<?> testLoginRedis() { return redis(); }

    @Bean(initMethod = "start", destroyMethod = "stop")
    GenericContainer<?> testCacheRedis() { return redis(); }

    private GenericContainer<?> redis() {
        return new GenericContainer<>("redis:7-alpine").withExposedPorts(6379)
                .withCommand("redis-server", "--requirepass", "test-password");
    }

    @Bean
    DynamicPropertyRegistrar containerProperties(PostgreSQLContainer<?> postgres,
            @Qualifier("testLoginRedis") GenericContainer<?> login,
            @Qualifier("testCacheRedis") GenericContainer<?> cache) {
        return registry -> {
            for (String name : new String[]{"main", "booking-us", "booking-ca"}) {
                String database = switch (name) {
                    case "booking-us" -> "booking_us";
                    case "booking-ca" -> "booking_ca";
                    default -> "roomscanner";
                };
                registry.add("app.datasource." + name + ".jdbc-url", () ->
                        "jdbc:postgresql://" + postgres.getHost() + ":" + postgres.getMappedPort(5432) + "/" + database);
                registry.add("app.datasource." + name + ".username", postgres::getUsername);
                registry.add("app.datasource." + name + ".password", postgres::getPassword);
            }
            registry.add("app.redis.login.host", login::getHost);
            registry.add("app.redis.login.port", () -> login.getMappedPort(6379));
            registry.add("app.redis.cache.host", cache::getHost);
            registry.add("app.redis.cache.port", () -> cache.getMappedPort(6379));
            registry.add("app.redis.login.password", () -> "test-password");
            registry.add("app.redis.cache.password", () -> "test-password");
        };
    }
}
