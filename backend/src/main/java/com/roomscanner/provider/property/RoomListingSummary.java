package com.roomscanner.provider.property;

import java.util.List;
import java.util.UUID;

/** One bookable room listing with its branch's location. quantity is the total, before bookings;
 * country picks the booking database that knows how many are taken. */
public record RoomListingSummary(
        UUID roomId, UUID providerId, String branchAddress, String city, String country,
        String name, String description, String bedType,
        int quantity, int pricePerNightCents,
        List<String> imageUrls, List<String> amenities) {}
