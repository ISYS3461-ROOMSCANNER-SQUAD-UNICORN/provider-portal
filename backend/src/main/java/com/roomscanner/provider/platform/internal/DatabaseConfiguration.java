package com.roomscanner.provider.platform.internal;

import javax.sql.DataSource;
import jakarta.persistence.EntityManagerFactory;
import com.zaxxer.hikari.HikariDataSource;
import org.flywaydb.core.Flyway;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.flyway.FlywayMigrationInitializer;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.orm.jpa.EntityManagerFactoryBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.DependsOn;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;

@Configuration(proxyBeanMethods = false)
class DatabaseConfiguration {
    @Bean @Primary @ConfigurationProperties("app.datasource.main")
    HikariDataSource mainDataSource() { return new HikariDataSource(); }

    @Bean @ConfigurationProperties("app.datasource.booking-us")
    HikariDataSource bookingUsDataSource() { return new HikariDataSource(); }

    @Bean @ConfigurationProperties("app.datasource.booking-ca")
    HikariDataSource bookingCaDataSource() { return new HikariDataSource(); }

    @Bean @Primary
    JdbcTemplate mainJdbcTemplate(@Qualifier("mainDataSource") DataSource source) {
        return new JdbcTemplate(source);
    }

    @Bean
    JdbcTemplate bookingUsJdbcTemplate(@Qualifier("bookingUsDataSource") DataSource source) {
        return new JdbcTemplate(source);
    }

    @Bean
    JdbcTemplate bookingCaJdbcTemplate(@Qualifier("bookingCaDataSource") DataSource source) {
        return new JdbcTemplate(source);
    }

    // Explicitly retain the main JPA manager: defining JDBC managers disables Boot's default.
    @Bean @Primary
    JpaTransactionManager transactionManager(EntityManagerFactory entityManagerFactory) {
        return new JpaTransactionManager(entityManagerFactory);
    }

    @Bean
    JdbcTransactionManager bookingUsTransactionManager(@Qualifier("bookingUsDataSource") DataSource source) {
        return new JdbcTransactionManager(source);
    }

    @Bean
    JdbcTransactionManager bookingCaTransactionManager(@Qualifier("bookingCaDataSource") DataSource source) {
        return new JdbcTransactionManager(source);
    }

    @Bean
    Flyway mainFlyway(@Qualifier("mainDataSource") DataSource source) {
        return migrations(source, "classpath:db/migration/main");
    }

    @Bean
    Flyway bookingUsFlyway(@Qualifier("bookingUsDataSource") DataSource source) {
        return migrations(source, "classpath:db/migration/booking");
    }

    @Bean
    Flyway bookingCaFlyway(@Qualifier("bookingCaDataSource") DataSource source) {
        return migrations(source, "classpath:db/migration/booking");
    }

    @Bean
    FlywayMigrationInitializer mainFlywayInitializer(@Qualifier("mainFlyway") Flyway flyway) {
        return new FlywayMigrationInitializer(flyway);
    }

    @Bean
    FlywayMigrationInitializer bookingUsFlywayInitializer(@Qualifier("bookingUsFlyway") Flyway flyway) {
        return new FlywayMigrationInitializer(flyway);
    }

    @Bean
    FlywayMigrationInitializer bookingCaFlywayInitializer(@Qualifier("bookingCaFlyway") Flyway flyway) {
        return new FlywayMigrationInitializer(flyway);
    }

    @Bean @Primary @DependsOn("mainFlywayInitializer")
    LocalContainerEntityManagerFactoryBean entityManagerFactory(
            EntityManagerFactoryBuilder builder, @Qualifier("mainDataSource") DataSource source) {
        // Booking entities must not be registered against the main database.
        return builder.dataSource(source)
                .packages("com.roomscanner.provider.auth", "com.roomscanner.provider.profile",
                        "com.roomscanner.provider.property", "com.roomscanner.provider.discount",
                        "com.roomscanner.provider.payment")
                .persistenceUnit("main").build();
    }

    private Flyway migrations(DataSource source, String location) {
        return Flyway.configure().dataSource(source).locations(location)
                .validateMigrationNaming(true).load();
    }
}
