package com.roomscanner.provider.property;

import java.util.List;
import java.util.UUID;

/** One branch with totals across its matching rooms. */
public record BranchSearchSummary(
        UUID providerId, UUID branchId, String branchName, String branchAddress,
        String accommodationType, String city, String country,
        int startingPriceCents, int availableRoomQuantity,
        List<String> amenities, List<String> bedTypes) {}