package com.roomscanner.provider.booking.internal.repository;

import java.util.UUID;
import java.util.function.Function;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** One shard's JDBC access and matching transaction boundary. SQL uses booking-qualified tables. */
public final class BookingDatabase {
    private final String countryCode;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate writes;
    private final TransactionTemplate reads;

    BookingDatabase(String countryCode, JdbcTemplate jdbc, PlatformTransactionManager manager) {
        this.countryCode = countryCode;
        this.jdbc = jdbc;
        this.writes = new TransactionTemplate(manager);
        this.reads = new TransactionTemplate(manager);
        this.reads.setReadOnly(true);
    }

    public String newId() {
        return countryCode + "-" + UUID.randomUUID();
    }

    /** All writes in the callback commit together; an exception rolls them back together. */
    public <T> T write(Function<JdbcTemplate, T> work) {
        return writes.execute(status -> work.apply(jdbc));
    }

    public <T> T read(Function<JdbcTemplate, T> work) {
        return reads.execute(status -> work.apply(jdbc));
    }
}
