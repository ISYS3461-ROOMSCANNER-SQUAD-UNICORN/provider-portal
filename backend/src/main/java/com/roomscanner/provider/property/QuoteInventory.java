package com.roomscanner.provider.property;

import java.util.Optional;
import java.util.UUID;

public interface QuoteInventory {
    Optional<Listing> find(UUID roomId);

    record Listing(UUID provider, UUID branch, String country, int quantity, int nightlyCents) {}
}
