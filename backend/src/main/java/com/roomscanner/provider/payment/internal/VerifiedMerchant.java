package com.roomscanner.provider.payment.internal;

import com.roomscanner.provider.payment.QuotePayee;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
class VerifiedMerchant implements QuotePayee {
    private final JdbcTemplate main;

    VerifiedMerchant(@Qualifier("mainJdbcTemplate") JdbcTemplate main) {
        this.main = main;
    }

    @Override
    public Optional<String> merchantId(UUID providerId) {
        return main.queryForList("""
                SELECT merchant_id FROM provider_payment_account
                WHERE provider_id = ? AND verified_at IS NOT NULL
                """, String.class, providerId).stream().filter(id -> !id.isBlank()).findFirst();
    }
}
