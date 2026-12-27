package com.roomscanner.provider;

import java.util.List;
import java.util.UUID;
import com.roomscanner.provider.booking.internal.repository.BookingDatabase;
import com.roomscanner.provider.booking.internal.repository.BookingShardRouter;
import com.roomscanner.provider.property.internal.repository.CountryRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Import(TestInfrastructure.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class BookingDatabaseTests {
    @Autowired BookingShardRouter router;
    @Autowired @Qualifier("mainJdbcTemplate") JdbcTemplate main;
    @Autowired @Qualifier("bookingUsJdbcTemplate") JdbcTemplate usa;
    @Autowired @Qualifier("bookingCaJdbcTemplate") JdbcTemplate canada;
    @Autowired @Qualifier("transactionManager") PlatformTransactionManager mainTransactions;
    @Autowired CountryRepository countries;

    @AfterEach
    void clearOnlyDisposableTestBookingData() {
        for (var jdbc : List.of(usa, canada)) {
            jdbc.execute("TRUNCATE booking.outgoing_message, booking.return_payout, booking.booking, booking.price_quote");
        }
    }

    @Test
    void bothCountrySchemasAndMigrationChecksumsMatchAndMainHasNoBookingTables() {
        var tables = List.of("booking", "outgoing_message", "price_quote", "return_payout");
        for (var jdbc : List.of(usa, canada)) {
            assertThat(jdbc.queryForList("""
                    SELECT table_name FROM information_schema.tables
                    WHERE table_schema = 'booking' ORDER BY table_name
                    """, String.class)).isEqualTo(tables);
            assertThat(jdbc.queryForObject("""
                    SELECT count(*) FROM information_schema.tables
                    WHERE table_schema = 'public' AND table_name IN ('booking','outgoing_message','price_quote','return_payout')
                    """, Integer.class)).isZero();
        }
        String columns = """
                SELECT table_name, column_name, data_type, is_nullable, column_default
                FROM information_schema.columns WHERE table_schema = 'booking'
                ORDER BY table_name, ordinal_position
                """;
        String constraints = """
                SELECT conname, pg_get_constraintdef(oid) AS definition FROM pg_constraint
                WHERE connamespace = 'booking'::regnamespace ORDER BY conname
                """;
        String indexes = "SELECT indexname, indexdef FROM pg_indexes WHERE schemaname = 'booking' ORDER BY indexname";
        String migrations = "SELECT version, checksum FROM flyway_schema_history WHERE success ORDER BY installed_rank";
        for (String query : List.of(columns, constraints, indexes, migrations)) {
            assertThat(usa.queryForList(query)).isEqualTo(canada.queryForList(query));
        }
        assertThat(main.queryForObject("""
                SELECT count(*) FROM information_schema.tables WHERE table_schema = 'booking'
                """, Integer.class)).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"US", "CA"})
    void branchCountrySavesAndIdReadsOnlyTheChosenShard(String country) {
        BookingDatabase database = router.forBranchCountry(country);
        Fixture f = fixture(database);
        database.write(jdbc -> {
            quote(jdbc, f);
            booking(jdbc, f, f.bookingId(), f.requestId(), f.payment());
            jdbc.update("UPDATE booking.price_quote SET consumed_at = CURRENT_TIMESTAMP WHERE id = ?", f.quoteId());
            return null;
        });

        assertThat(f.bookingId()).startsWith(country + "-");
        String found = router.forId(f.bookingId()).read(jdbc -> jdbc.queryForObject(
                "SELECT id FROM booking.booking WHERE id = ?", String.class, f.bookingId()));
        assertThat(found).isEqualTo(f.bookingId());
        Boolean consumed = router.forId(f.quoteId()).read(jdbc -> jdbc.queryForObject(
                "SELECT consumed_at IS NOT NULL FROM booking.price_quote WHERE id = ?", Boolean.class, f.quoteId()));
        assertThat(consumed).isTrue();
        JdbcTemplate other = country.equals("US") ? canada : usa;
        assertThat(count(other, "booking", "id", f.bookingId())).isZero();
        assertThat(count(other, "price_quote", "id", f.quoteId())).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"US", "CA"})
    void failureAfterNewBookingRollsBackQuoteBookingAndHoldConsumption(String country) {
        BookingDatabase database = router.forBranchCountry(country);
        Fixture f = fixture(database);
        assertThatThrownBy(() -> database.write(jdbc -> {
            quote(jdbc, f);
            booking(jdbc, f, f.bookingId(), f.requestId(), f.payment());
            jdbc.update("UPDATE booking.price_quote SET consumed_at = CURRENT_TIMESTAMP WHERE id = ?", f.quoteId());
            throw new IllegalStateException("Simulated failure before commit");
        })).isInstanceOf(IllegalStateException.class);
        JdbcTemplate jdbc = country.equals("US") ? usa : canada;
        assertThat(count(jdbc, "price_quote", "id", f.quoteId())).isZero();
        assertThat(count(jdbc, "booking", "id", f.bookingId())).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"US", "CA"})
    void failedNoticeRollsBackCancellationAndPayoutOnBothShards(String country) {
        BookingDatabase database = router.forBranchCountry(country);
        Fixture f = fixture(database);
        database.write(jdbc -> {
            quote(jdbc, f);
            booking(jdbc, f, f.bookingId(), f.requestId(), f.payment());
            return null;
        });
        assertThatThrownBy(() -> database.write(jdbc -> {
            jdbc.update("""
                    UPDATE booking.booking SET status = 'CANCELLED', cancelled_by = 'RECEPTIONIST', version = version + 1
                    WHERE id = ?
                    """, f.bookingId());
            payout(jdbc, f, database.newId(), 1);
            notice(jdbc, f, "INVALID_NOTICE_TYPE");
            return null;
        })).isInstanceOf(DataIntegrityViolationException.class);
        database.read(jdbc -> {
            assertThat(jdbc.queryForObject("SELECT status FROM booking.booking WHERE id = ?", String.class, f.bookingId()))
                    .isEqualTo("PENDING");
            assertThat(jdbc.queryForObject("SELECT version FROM booking.booking WHERE id = ?", Integer.class, f.bookingId()))
                    .isEqualTo(1);
            assertThat(count(jdbc, "return_payout", "quote_id", f.quoteId())).isZero();
            assertThat(count(jdbc, "outgoing_message", "quote_id", f.quoteId())).isZero();
            return null;
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"US", "CA"})
    void cancellationPayoutAndNoticeCanCommitTogether(String country) {
        BookingDatabase database = router.forBranchCountry(country);
        Fixture f = fixture(database);
        database.write(jdbc -> {
            quote(jdbc, f);
            booking(jdbc, f, f.bookingId(), f.requestId(), f.payment());
            jdbc.update("UPDATE booking.booking SET status = 'CANCELLED', cancelled_by = 'RECEPTIONIST' WHERE id = ?", f.bookingId());
            payout(jdbc, f, database.newId(), 1);
            notice(jdbc, f, "BOOKING_CANCELLED");
            return null;
        });
        database.read(jdbc -> {
            assertThat(count(jdbc, "return_payout", "quote_id", f.quoteId())).isEqualTo(1);
            assertThat(count(jdbc, "outgoing_message", "quote_id", f.quoteId())).isEqualTo(1);
            return null;
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"US", "CA"})
    void duplicateBookingIdentitiesAndPayoutAttemptsAreRejected(String country) {
        BookingDatabase database = router.forBranchCountry(country);
        Fixture f = fixture(database);
        Fixture second = fixture(database);
        database.write(jdbc -> {
            quote(jdbc, f);
            quote(jdbc, second);
            booking(jdbc, f, f.bookingId(), f.requestId(), f.payment());
            return null;
        });
        assertThatThrownBy(() -> database.write(jdbc -> {
            booking(jdbc, f, database.newId(), second.requestId(), second.payment());
            return null;
        })).isInstanceOf(DataIntegrityViolationException.class); // one quote, one booking
        assertThatThrownBy(() -> database.write(jdbc -> {
            booking(jdbc, second, second.bookingId(), f.requestId(), second.payment());
            return null;
        })).isInstanceOf(DataIntegrityViolationException.class); // one request, one booking
        assertThatThrownBy(() -> database.write(jdbc -> {
            booking(jdbc, second, second.bookingId(), second.requestId(), f.payment());
            return null;
        })).isInstanceOf(DataIntegrityViolationException.class); // one payment, one booking
        database.write(jdbc -> { payout(jdbc, f, database.newId(), 1); return null; });
        assertThatThrownBy(() -> database.write(jdbc -> {
            payout(jdbc, f, database.newId(), 1);
            return null;
        })).isInstanceOf(DataIntegrityViolationException.class);
        database.write(jdbc -> { payout(jdbc, f, database.newId(), 2); return null; });
    }

    @Test
    void addingShardManagersPreservesMainJpaTransactions() {
        main.update("INSERT INTO country (code, name) VALUES ('ZZ', 'Rollback test')");
        try {
            assertThatThrownBy(() -> new TransactionTemplate(mainTransactions).execute(status -> {
                countries.deleteById("ZZ");
                countries.flush();
                assertThat(countries.findById("ZZ")).isEmpty();
                throw new IllegalStateException("Main database must still roll back");
            })).isInstanceOf(IllegalStateException.class);
            assertThat(countries.findById("ZZ")).isPresent();
        } finally {
            main.update("DELETE FROM country WHERE code = 'ZZ'");
        }
    }

    private Fixture fixture(BookingDatabase database) {
        return new Fixture(database.newId(), database.newId(), UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), UUID.randomUUID().toString(), UUID.randomUUID().toString());
    }

    private void quote(JdbcTemplate jdbc, Fixture f) {
        jdbc.update("""
                INSERT INTO booking.price_quote
                (id, customer_id, membership_tier, provider_id, branch_id, room_id, check_in, check_out,
                 room_quantity, adults, children, nightly_price, subtotal, discount_amount, total, currency, expires_at)
                VALUES (?, 'cp-customer', 'STANDARD', ?, ?, ?, DATE '2026-12-18', DATE '2026-12-20',
                        1, 2, 0, 12000, 24000, 0, 24000, 'USD', CURRENT_TIMESTAMP + INTERVAL '15 minutes')
                """, f.quoteId(), f.providerId(), f.branchId(), f.roomId());
    }

    private void booking(JdbcTemplate jdbc, Fixture f, String id, String request, String payment) {
        jdbc.update("""
                INSERT INTO booking.booking
                (id, quote_id, request_id, request_hash, customer_id, customer_email, customer_phone, customer_country,
                 provider_id, branch_id, room_id, provider_name, branch_name, branch_address, room_name,
                 check_in, check_out, room_quantity, adults, children, total_paid, discount_amount, currency,
                 payment_reference, payer_order_id, payer_paypal_account_id)
                VALUES (?, ?, ?, 'request-hash', 'cp-customer', 'guest@example.com', '+12125550148', 'US',
                        ?, ?, ?, 'Test hotel', 'Test branch', 'Test address', 'Test room',
                        DATE '2026-12-18', DATE '2026-12-20', 1, 2, 0, 24000, 0, 'USD', ?, 'order', 'payer-id')
                """, id, f.quoteId(), request, f.providerId(), f.branchId(), f.roomId(), payment);
    }

    private void payout(JdbcTemplate jdbc, Fixture f, String id, int attempt) {
        jdbc.update("""
                INSERT INTO booking.return_payout
                (id, quote_id, booking_id, payment_reference, attempt_no, amount, currency, payer_paypal_account_id)
                VALUES (?, ?, ?, ?, ?, 24000, 'USD', 'payer-id')
                """, id, f.quoteId(), f.bookingId(), f.payment(), attempt);
    }

    private void notice(JdbcTemplate jdbc, Fixture f, String type) {
        jdbc.update("""
                INSERT INTO booking.outgoing_message (id, type, quote_id, booking_id, payload)
                VALUES (?, ?, ?, ?, '{"version":1}'::jsonb)
                """, UUID.randomUUID(), type, f.quoteId(), f.bookingId());
    }

    private int count(JdbcTemplate jdbc, String table, String key, String id) {
        return jdbc.queryForObject("SELECT count(*) FROM booking." + table + " WHERE " + key + " = ?", Integer.class, id);
    }

    private record Fixture(String quoteId, String bookingId, UUID providerId, UUID branchId, UUID roomId,
                           String requestId, String payment) {}
}
