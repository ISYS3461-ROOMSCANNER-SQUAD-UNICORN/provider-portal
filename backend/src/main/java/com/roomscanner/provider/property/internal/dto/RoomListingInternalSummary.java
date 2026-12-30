package com.roomscanner.provider.property.internal.dto;

import java.util.List;
import java.util.UUID;

import com.roomscanner.provider.discount.DiscountSummary;
import com.roomscanner.provider.property.AmenitySummary;

// What the room table (GET .../rooms) shows per row
public record RoomListingInternalSummary(
    UUID id,
    String name,
    String bedType,
    Integer capacity,
    Integer pricePerNight,
    Integer quantity,
    String description,
    Integer photoCount, // TODO: count room_image rows once photo upload exists
    List<AmenitySummary> amenities,
    DiscountSummary discount // null when the room has no discount
) {}
