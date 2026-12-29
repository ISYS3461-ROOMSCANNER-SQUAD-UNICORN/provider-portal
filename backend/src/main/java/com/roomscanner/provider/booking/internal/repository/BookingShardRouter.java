package com.roomscanner.provider.booking.internal.repository;

import java.util.List;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;

/** Routes new records by the branch's ISO country; existing records by their own ID. */
@Component
public class BookingShardRouter {
    private static final Pattern ID = Pattern.compile(
            "(?:US|CA)-[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");
    private final BookingDatabase usa;
    private final BookingDatabase canada;

    public BookingShardRouter(
            @Qualifier("bookingUsJdbcTemplate") JdbcTemplate usa,
            @Qualifier("bookingUsTransactionManager") PlatformTransactionManager usaTransactions,
            @Qualifier("bookingCaJdbcTemplate") JdbcTemplate canada,
            @Qualifier("bookingCaTransactionManager") PlatformTransactionManager canadaTransactions) {
        this.usa = new BookingDatabase("US", usa, usaTransactions);
        this.canada = new BookingDatabase("CA", canada, canadaTransactions);
    }

    /** Call with the country read from Property, never the customer's country. */
    public BookingDatabase forBranchCountry(String countryCode) {
        if ("US".equals(countryCode)) return usa;
        if ("CA".equals(countryCode)) return canada;
        throw new IllegalArgumentException("Booking branch country must be US or CA");
    }

    /** For jobs that scan both databases. */
    public List<BookingDatabase> all() {
        return List.of(usa, canada);
    }

    /** Invalid IDs fail before opening a database connection; there is no fallback shard. */
    public BookingDatabase forId(String id) {
        if (id == null || !ID.matcher(id).matches()) {
            throw new IllegalArgumentException("Booking ID must be US- or CA- followed by a UUID");
        }
        return forBranchCountry(id.substring(0, 2));
    }
}
