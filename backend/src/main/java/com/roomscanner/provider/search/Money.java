package com.roomscanner.provider.search;

import java.math.BigDecimal;

/** The contract's money shape (§3.2). PP keeps whole cents everywhere else. */
public record Money(BigDecimal amount, String currency) {
    public static Money usdFromCents(int cents) {
        return new Money(BigDecimal.valueOf(cents, 2), "USD");
    }
}