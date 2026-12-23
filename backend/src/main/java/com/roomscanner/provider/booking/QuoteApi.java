package com.roomscanner.provider.booking;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public interface QuoteApi {
    Quote create(Request request);

    record Request(@NotBlank @Size(max = 255) String customerId,
                   @NotNull Tier membershipTier, @NotNull UUID roomId,
                   @NotNull LocalDate checkIn, @NotNull LocalDate checkOut,
                   @NotNull @Positive Integer roomQuantity, @NotNull @Positive Integer adults,
                   @NotNull @PositiveOrZero Integer children,
                   @Pattern(regexp = "(US|CA)-[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}") String quoteId) {}

    enum Tier { STANDARD, PREMIUM }

    record Money(BigDecimal amount, String currency) {
        public static Money usd(int cents) {
            return new Money(BigDecimal.valueOf(cents, 2), "USD");
        }
    }

    record Quote(String quoteId, Instant expiresAt, int nights, Money subtotal, Money discount,
                 Money total, UUID discountPolicyId, String payeeMerchantId) {}

    class Rejected extends RuntimeException {
        public final int status;
        public final String code;

        public Rejected(int status, String code, String message) {
            super(message);
            this.status = status;
            this.code = code;
        }
    }
}
