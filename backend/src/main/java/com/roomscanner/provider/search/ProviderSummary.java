package com.roomscanner.provider.search;

import java.util.List;
import java.util.UUID;

/** One search result: one branch (contract §5.1, D08). */
public record ProviderSummary(
        UUID providerId, String providerName, UUID branchId, String branchName, String branchAddress,
        String accommodationType, String city, String country, String logoUrl,
        Money startingPricePerNight, List<String> amenities,
        int availableRoomQuantity, List<String> roomBedTypesOffered) {}