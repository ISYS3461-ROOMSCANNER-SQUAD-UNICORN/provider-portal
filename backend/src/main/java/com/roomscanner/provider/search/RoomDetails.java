package com.roomscanner.provider.search;

import java.util.List;
import java.util.UUID;

/** One room in SEARCH-03 (contract §5.3). */
public record RoomDetails(
        UUID roomId, UUID providerId, String city, String branchAddress, String description,
        String roomName, String bedType, int availableQuantity,
        Money pricePerNight, List<String> imageUrls, List<String> amenities,
        String discountPolicyId) {}
