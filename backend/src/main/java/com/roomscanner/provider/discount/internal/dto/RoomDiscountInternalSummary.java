package com.roomscanner.provider.discount.internal.dto;

import java.util.UUID;

// Projection for RoomDiscountRepository.findDiscountsForRooms: a room joined with its package.
public record RoomDiscountInternalSummary(
    UUID roomId, 
    UUID packageId, 
    String packageName, 
    Integer percent
) {}
