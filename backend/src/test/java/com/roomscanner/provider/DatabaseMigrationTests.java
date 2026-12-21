package com.roomscanner.provider;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DatabaseMigrationTests {
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("roomscanner").withInitScript("create-test-databases.sql");
    static JdbcTemplate main;
    static JdbcTemplate usa;
    static JdbcTemplate canada;

    @BeforeAll
    static void upgradeExistingV1AndBookingV2Databases() {
        POSTGRES.start();
        main = database("roomscanner");
        usa = database("booking_us");
        canada = database("booking_ca");
        for (var jdbc : List.of(main, usa, canada)) {
            String stream = jdbc == main ? "main" : "booking";
            var initial = migration(jdbc, stream).target("1").load();
            assertThat(initial.migrate().migrationsExecuted).isEqualTo(1);
            var v1Checksums = checksums(jdbc);
            String savedQuote = null;
            if (jdbc != main) {
                // #146's V2 may already be applied, including real quotes in booking.*.
                migration(jdbc, stream).target("2").load().migrate();
                savedQuote = insertQuote(jdbc, jdbc == usa ? "US-" : "CA-");
            }
            var existingChecksums = checksums(jdbc);
            var current = migration(jdbc, stream).load();
            int pending = current.info().pending().length;
            assertThat(current.migrate().migrationsExecuted).isEqualTo(pending);
            current.validate();
            assertThat(current.info().pending()).isEmpty();
            assertThat(current.migrate().migrationsExecuted).isZero();
            assertThat(checksums(jdbc)).containsAll(v1Checksums).containsAll(existingChecksums);
            if (savedQuote != null) {
                assertThat(jdbc.queryForObject("SELECT adults FROM booking.price_quote WHERE id = ?",
                        Integer.class, savedQuote)).isEqualTo(2);
                jdbc.update("DELETE FROM booking.price_quote WHERE id = ?", savedQuote);
            }
        }
    }

    @AfterAll
    static void stopDatabase() {
        POSTGRES.stop();
    }

    @Test
    void allErdTablesExistInTheCorrectDatabases() {
        assertThat(tables(main, "public")).containsExactlyInAnyOrder("country", "city", "provider_account",
                "provider_profile", "branch", "room_listing", "room_image", "amenity",
                "room_amenity", "archived_room_listing", "discount_package", "room_discount",
                "provider_payment_account", "pms_subscription", "shedlock");
        for (var shard : List.of(usa, canada)) {
            assertThat(tables(shard, "booking")).containsExactlyInAnyOrder(
                    "price_quote", "booking", "return_payout", "outgoing_message");
            assertThat(tables(shard, "public")).isEmpty();
        }
        assertThat(tables(main, "booking")).isEmpty();
        assertThat(main.queryForList("SELECT code FROM country ORDER BY code", String.class))
                .containsExactly("CA", "US");
        assertThat(main.queryForObject("SELECT count(*) FROM amenity", Integer.class)).isEqualTo(7);
        assertThat(usa.queryForList("""
                SELECT table_name, column_name, data_type, is_nullable, column_default
                FROM information_schema.columns WHERE table_schema = 'booking'
                  AND table_name <> 'flyway_schema_history' ORDER BY table_name, ordinal_position
                """)).isEqualTo(canada.queryForList("""
                SELECT table_name, column_name, data_type, is_nullable, column_default
                FROM information_schema.columns WHERE table_schema = 'booking'
                  AND table_name <> 'flyway_schema_history' ORDER BY table_name, ordinal_position
                """));
    }

    @Test
    void cityNamesAreUniqueWithinEachCountryIgnoringCase() {
        for (String duplicate : List.of("Example city", "EXAMPLE CITY")) {
            assertThatThrownBy(() -> inTransaction(main, jdbc -> {
                jdbc.update("INSERT INTO city VALUES (?, 'US', 'Example city', 'America/New_York')", UUID.randomUUID());
                jdbc.update("INSERT INTO city VALUES (?, 'US', ?, 'America/New_York')", UUID.randomUUID(), duplicate);
            })).isInstanceOf(DataIntegrityViolationException.class);
        }
        inTransaction(main, jdbc -> {
            jdbc.update("INSERT INTO city VALUES (?, 'US', 'Example city', 'America/New_York')", UUID.randomUUID());
            jdbc.update("INSERT INTO city VALUES (?, 'CA', 'Example city', 'America/Toronto')", UUID.randomUUID());
        });
    }

    @Test
    void localAccountsRequirePasswordsAndDeferGoogleColumns() {
        assertThat(main.queryForList("""
                SELECT column_name FROM information_schema.columns
                WHERE table_schema = 'public' AND table_name = 'provider_account'
                """, String.class)).doesNotContain("auth_provider", "google_subject");
        assertThatThrownBy(() -> inTransaction(main, jdbc -> {
            insertAccount(jdbc, "local@example.test");
            jdbc.update("UPDATE provider_account SET password_hash = NULL WHERE email = 'local@example.test'");
        })).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void bothShardsRequireAdultsAndAllowZeroChildren() {
        for (var shard : List.of(usa, canada)) {
            String prefix = shard == usa ? "US-" : "CA-";
            for (String table : List.of("price_quote", "booking")) {
                for (int invalidAdults : new int[]{0, -1}) {
                    assertThatThrownBy(() -> inTransaction(shard, jdbc -> {
                        String quote = insertQuote(jdbc, prefix);
                        String id = table.equals("price_quote") ? quote
                                : insertBooking(jdbc, prefix, quote, "request", "capture");
                        // Enough children to satisfy the separate room-count rule.
                        jdbc.update("UPDATE booking." + table + " SET adults = ?, children = 2 WHERE id = ?",
                                invalidAdults, id);
                    })).isInstanceOf(DataIntegrityViolationException.class);
                }
                assertThatThrownBy(() -> inTransaction(shard, jdbc -> {
                    String quote = insertQuote(jdbc, prefix);
                    String id = table.equals("price_quote") ? quote
                            : insertBooking(jdbc, prefix, quote, "request", "capture");
                    jdbc.update("UPDATE booking." + table + " SET children = -1 WHERE id = ?", id);
                })).isInstanceOf(DataIntegrityViolationException.class);
                inTransaction(shard, jdbc -> {
                    String quote = insertQuote(jdbc, prefix);
                    String id = table.equals("price_quote") ? quote
                            : insertBooking(jdbc, prefix, quote, "request", "capture");
                    assertThat(jdbc.update("UPDATE booking." + table + " SET adults = 1, children = 0 WHERE id = ?", id))
                            .isEqualTo(1);
                });
            }
        }
    }

    @Test
    void roomsAndArchivesRequirePositiveCombinedCapacity() {
        for (String table : List.of("room_listing", "archived_room_listing")) {
            inTransaction(main, jdbc -> insertRoom(jdbc, table, 4));
            for (Integer invalid : new Integer[]{null, 0, -1}) {
                assertThatThrownBy(() -> inTransaction(main, jdbc -> insertRoom(jdbc, table, invalid)))
                        .isInstanceOf(DataIntegrityViolationException.class);
            }
        }
    }

    @Test
    void propertyReferencesAreRealForeignKeysButAuthReferencesAreIdsOnly() {
        // A provider owned by Auth need not exist for Property/Profile/Payment/Discount SQL to run.
        inTransaction(main, jdbc -> {
            insertRoom(jdbc, "room_listing", 2);
            jdbc.update("INSERT INTO provider_profile(provider_id, category) VALUES (?, 'HOTEL')", UUID.randomUUID());
            jdbc.update("""
                    INSERT INTO discount_package(id, provider_id, name, percent, status)
                    VALUES (?, ?, 'Example', 10, 'ACTIVE')
                    """, UUID.randomUUID(), UUID.randomUUID());
        });
        assertThat(main.queryForList("""
                SELECT rel.relname || '.' || a.attname
                FROM pg_constraint c JOIN pg_class rel ON rel.oid = c.conrelid
                JOIN pg_namespace n ON n.oid = rel.relnamespace
                JOIN pg_attribute a ON a.attrelid = c.conrelid AND a.attnum = ANY(c.conkey)
                WHERE c.contype = 'f' AND n.nspname = 'public'
                """, String.class)).doesNotContain("branch.provider_id", "provider_profile.provider_id",
                        "discount_package.provider_id", "room_discount.room_id",
                        "provider_payment_account.provider_id", "pms_subscription.provider_id");
        assertThatThrownBy(() -> inTransaction(main, jdbc -> jdbc.update("""
                INSERT INTO branch(id, provider_id, name, address, city_id)
                VALUES (?, ?, 'Missing city', 'Address', ?)
                """, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID())))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void accountIdentityAndRoomAmenityUniquenessAreEnforced() {
        assertThatThrownBy(() -> inTransaction(main, jdbc -> {
            insertAccount(jdbc, "same@example.test");
            insertAccount(jdbc, "same@example.test");
        })).isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> inTransaction(main, jdbc -> {
            UUID room = insertRoom(jdbc, "room_listing", 2);
            jdbc.update("INSERT INTO room_amenity VALUES (?, 'FREE_WIFI')", room);
            jdbc.update("INSERT INTO room_amenity VALUES (?, 'FREE_WIFI')", room);
        })).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void bookingRetriesCannotConsumeAQuoteRequestOrPaymentTwice() {
        for (var shard : List.of(usa, canada)) {
            String prefix = shard == usa ? "US-" : "CA-";
            for (String duplicate : List.of("quote", "request", "payment")) {
                assertThatThrownBy(() -> inTransaction(shard, jdbc -> {
                    String quote = insertQuote(jdbc, prefix);
                    insertBooking(jdbc, prefix, quote, "request-1", "capture-1");
                    insertBooking(jdbc, prefix,
                            duplicate.equals("quote") ? quote : insertQuote(jdbc, prefix),
                            duplicate.equals("request") ? "request-1" : "request-2",
                            duplicate.equals("payment") ? "capture-1" : "capture-2");
                })).isInstanceOf(DataIntegrityViolationException.class);
            }
            // Quotes on one country's database do not appear on the other.
            inTransaction(shard, jdbc -> {
                String quote = insertQuote(jdbc, prefix);
                var other = shard == usa ? canada : usa;
                assertThat(other.queryForObject("SELECT count(*) FROM booking.price_quote WHERE id = ?",
                        Integer.class, quote)).isZero();
            });
        }
    }

    @Test
    void refusedBookingsCanHavePayoutsAndNoticesWithoutABooking() {
        for (var shard : List.of(usa, canada)) {
            inTransaction(shard, jdbc -> {
                String quote = insertQuote(jdbc, shard == usa ? "US-" : "CA-");
                insertPayout(jdbc, quote, "capture", 1, "request");
                insertPayout(jdbc, quote, "capture", 2, null);
                insertPayout(jdbc, quote, "another-capture", 1, null);
                jdbc.update("""
                        INSERT INTO booking.outgoing_message(id, type, quote_id, payload)
                        VALUES (?, 'PAYOUT_UPDATED', ?, '{"booking":null}'::jsonb)
                        """, UUID.randomUUID(), quote);
                assertThat(jdbc.queryForObject("SELECT count(*) FROM booking.booking", Integer.class)).isZero();
                assertThat(jdbc.queryForObject("SELECT count(*) FROM booking.return_payout", Integer.class)).isEqualTo(3);
                assertThatThrownBy(() -> jdbc.update("""
                        INSERT INTO booking.outgoing_message(id, type, quote_id, payload)
                        VALUES (?, 'PAYOUT_UPDATED', ?, '{}'::jsonb)
                        """, UUID.randomUUID(), "missing-quote"))
                        .isInstanceOf(DataIntegrityViolationException.class);
            });
        }
    }

    @Test
    void duplicatePayoutAttemptsAndRequestIdsAreRejected() {
        for (String duplicate : List.of("attempt", "request")) {
            assertThatThrownBy(() -> inTransaction(usa, jdbc -> {
                String quote = insertQuote(jdbc, "US-");
                insertPayout(jdbc, quote, "capture", 1, "request");
                insertPayout(jdbc, quote, duplicate.equals("attempt") ? "capture" : "capture-2",
                        1, duplicate.equals("request") ? "request" : null);
            })).isInstanceOf(DataIntegrityViolationException.class);
        }
    }

    @Test
    void cancellationRequestIdsAreOptionalButUniqueWhenSet() {
        inTransaction(usa, jdbc -> {
            String first = insertBooking(jdbc, "US-", insertQuote(jdbc, "US-"), "request-1", "capture-1");
            String second = insertBooking(jdbc, "US-", insertQuote(jdbc, "US-"), "request-2", "capture-2");
            jdbc.update("UPDATE booking.booking SET cancel_request_id = 'cancel-1', cancel_request_hash = 'hash' WHERE id = ?", first);
            assertThatThrownBy(() -> jdbc.update(
                    "UPDATE booking.booking SET cancel_request_id = 'cancel-1', cancel_request_hash = 'hash' WHERE id = ?", second))
                    .isInstanceOf(DataIntegrityViolationException.class);
        });
    }

    private static JdbcTemplate database(String name) {
        return new JdbcTemplate(new DriverManagerDataSource("jdbc:postgresql://" + POSTGRES.getHost()
                + ":" + POSTGRES.getMappedPort(5432) + "/" + name,
                POSTGRES.getUsername(), POSTGRES.getPassword()));
    }

    private static org.flywaydb.core.api.configuration.FluentConfiguration migration(JdbcTemplate jdbc, String stream) {
        return Flyway.configure().dataSource(jdbc.getDataSource())
                .locations("classpath:db/migration/" + stream).validateMigrationNaming(true);
    }

    private static List<Map<String, Object>> checksums(JdbcTemplate jdbc) {
        return jdbc.queryForList("SELECT version, checksum FROM flyway_schema_history WHERE success ORDER BY installed_rank");
    }

    private static List<String> tables(JdbcTemplate jdbc, String schema) {
        return jdbc.queryForList("""
                SELECT table_name FROM information_schema.tables
                WHERE table_schema = ? AND table_name <> 'flyway_schema_history'
                """, String.class, schema);
    }

    private static void inTransaction(JdbcTemplate jdbc, Consumer<JdbcTemplate> action) {
        DataSource source = jdbc.getDataSource();
        new TransactionTemplate(new DataSourceTransactionManager(source)).executeWithoutResult(status -> {
            try { action.accept(jdbc); } finally { status.setRollbackOnly(); }
        });
    }

    private static UUID insertRoom(JdbcTemplate jdbc, String table, Integer capacity) {
        UUID city = UUID.randomUUID();
        UUID branch = UUID.randomUUID();
        UUID room = UUID.randomUUID();
        jdbc.update("INSERT INTO city VALUES (?, 'US', ?, 'America/New_York')", city, "Example city " + city);
        jdbc.update("INSERT INTO branch(id, provider_id, name, address, city_id) VALUES (?, ?, 'Example', 'Address', ?)",
                branch, UUID.randomUUID(), city);
        String archive = table.equals("archived_room_listing")
                ? ", amenities, images, created_at" : "";
        String values = table.equals("archived_room_listing")
                ? ", '[]'::jsonb, '[]'::jsonb, CURRENT_TIMESTAMP" : "";
        jdbc.update("INSERT INTO " + table
                + "(id, branch_id, name, bed_type, quantity, capacity, price_per_night, currency" + archive + ")"
                + " VALUES (?, ?, 'Example', 'DOUBLE_BED', 1, ?, 10000, 'USD'" + values + ")",
                room, branch, capacity);
        return room;
    }

    private static void insertAccount(JdbcTemplate jdbc, String email) {
        jdbc.update("""
                INSERT INTO provider_account(id, email, phone, country_of_residence, company_name,
                    address, password_hash, status)
                VALUES (?, ?, ?, 'US', 'Example', 'Address', 'test-hash', 'PENDING_ACTIVATION')
                """, UUID.randomUUID(), email, UUID.randomUUID().toString());
    }

    private static String insertQuote(JdbcTemplate jdbc, String prefix) {
        String id = prefix + UUID.randomUUID();
        jdbc.update("""
                INSERT INTO booking.price_quote(id, customer_id, membership_tier, provider_id, branch_id, room_id,
                    check_in, check_out, room_quantity, adults, children, nightly_price,
                    subtotal, discount_amount, total, currency, expires_at)
                VALUES (?, 'customer', 'STANDARD', ?, ?, ?, CURRENT_DATE + 1, CURRENT_DATE + 2,
                    1, 2, 0, 10000, 10000, 0, 10000, 'USD', CURRENT_TIMESTAMP + interval '15 minutes')
                """, id, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
        return id;
    }

    private static String insertBooking(JdbcTemplate jdbc, String prefix, String quote, String request, String capture) {
        String id = prefix + UUID.randomUUID();
        jdbc.update("""
                INSERT INTO booking.booking(id, quote_id, request_id, request_hash, customer_id, customer_email,
                    customer_phone, customer_country, provider_id, branch_id, room_id, provider_name,
                    branch_name, branch_address, room_name, check_in, check_out, room_quantity, adults,
                    children, total_paid, discount_amount, currency, payment_reference, payer_order_id,
                    payer_paypal_account_id, status)
                VALUES (?, ?, ?, 'hash', 'customer', 'guest@example.test', '+12025550123', 'US',
                    ?, ?, ?, 'Provider', 'Branch', 'Address', 'Room', CURRENT_DATE + 1, CURRENT_DATE + 2,
                    1, 2, 0, 10000, 0, 'USD', ?, 'order', 'payer', 'PENDING')
                """, id, quote, request, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), capture);
        return id;
    }

    private static void insertPayout(JdbcTemplate jdbc, String quote, String capture, int attempt, String request) {
        jdbc.update("""
                INSERT INTO booking.return_payout(id, quote_id, payment_reference, attempt_no, amount, currency,
                    payer_paypal_account_id, status, version, request_id, request_hash)
                VALUES (?, ?, ?, ?, 10000, 'USD', 'payer', 'PENDING', ?, ?, ?)
                """, quote.substring(0, 3) + UUID.randomUUID(), quote, capture, attempt, attempt,
                request, request == null ? null : "hash");
    }
}
