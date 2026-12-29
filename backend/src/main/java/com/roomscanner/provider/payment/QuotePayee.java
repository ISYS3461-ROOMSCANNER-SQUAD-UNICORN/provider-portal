package com.roomscanner.provider.payment;

import java.util.Optional;
import java.util.UUID;

public interface QuotePayee {
    Optional<String> merchantId(UUID providerId);
}
