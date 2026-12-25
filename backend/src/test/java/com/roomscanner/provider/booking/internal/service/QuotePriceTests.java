package com.roomscanner.provider.booking.internal.service;

import com.roomscanner.provider.booking.QuoteApi.Rejected;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class QuotePriceTests {
    @Test
    void halfCentsRoundUpOnceOnTheStay() {
        assertThat(QuotePrice.calculate(1005, 3, 1, 10)).isEqualTo(new QuotePrice(3015, 302, 2713));
        assertThat(QuotePrice.calculate(1005, 2, 2, 10)).isEqualTo(new QuotePrice(4020, 402, 3618));
    }

    @Test
    void overflowNeverBecomesAnUnderpricedQuote() {
        assertThatThrownBy(() -> QuotePrice.calculate(1_000_000, 100, 100, 0))
                .isInstanceOf(Rejected.class);
    }
}
