package com.roomscanner.provider;

import com.roomscanner.provider.booking.internal.repository.BookingShardRouter;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

class BookingShardRouterTests {
    private final JdbcTemplate usa = mock(JdbcTemplate.class);
    private final JdbcTemplate canada = mock(JdbcTemplate.class);
    private final PlatformTransactionManager usaTransactions = mock(PlatformTransactionManager.class);
    private final PlatformTransactionManager canadaTransactions = mock(PlatformTransactionManager.class);
    private final BookingShardRouter router = new BookingShardRouter(usa, usaTransactions, canada, canadaTransactions);

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "VN", "USA", "us", " CA"})
    void unsupportedCountryNeverFallsBackToAnotherDatabase(String country) {
        assertThatThrownBy(() -> router.forBranchCountry(country)).isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(usa, canada, usaTransactions, canadaTransactions);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "US-", "CA-not-a-uuid", "US-1-1-1-1-1", "GB-00000000-0000-0000-0000-000000000000",
            "00000000-0000-0000-0000-000000000000", " US-00000000-0000-0000-0000-000000000000"})
    void malformedIdNeverQueriesEitherDatabase(String id) {
        assertThatThrownBy(() -> router.forId(id)).isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(usa, canada, usaTransactions, canadaTransactions);
    }
}
