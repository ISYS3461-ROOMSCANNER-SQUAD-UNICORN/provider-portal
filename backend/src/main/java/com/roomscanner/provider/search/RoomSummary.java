package com.roomscanner.provider.search;

import java.util.List;
import java.util.UUID;

/** One room listing in SEARCH-02 (contract §5.2). */
public record RoomSummary(
        UUID roomId, String roomName, String bedType, int availableQuantity,
        Money pricePerNight, List<String> imageUrls, List<String> amenities) {}
