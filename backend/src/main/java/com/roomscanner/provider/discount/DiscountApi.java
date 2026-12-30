package com.roomscanner.provider.discount;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Public API other modules use. property calls this to show and set a room's discount. */
public interface DiscountApi {

    // For the room form's dropdown
    List<DiscountSummary> activePackagesForProvider(UUID providerId);

    // One lookup per branch's room list, instead of one per room
    Map<UUID, DiscountSummary> discountsForRooms(UUID providerId, Collection<UUID> roomIds);

    // For one room's edit form
    Optional<DiscountSummary> discountForRoom(UUID providerId, UUID roomId);

    /** Replaces the room's discount. Throws 400 if the package isn't active or isn't the provider's. */
    void setRoomDiscount(UUID providerId, UUID roomId, UUID packageId);

    // No-op if the room has no discount
    void clearRoomDiscount(UUID roomId);
}
