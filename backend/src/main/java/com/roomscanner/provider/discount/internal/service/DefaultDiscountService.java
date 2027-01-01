package com.roomscanner.provider.discount.internal.service;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.roomscanner.provider.discount.DiscountApi;
import com.roomscanner.provider.discount.DiscountSummary;
import com.roomscanner.provider.discount.internal.domain.RoomDiscount;
import com.roomscanner.provider.discount.internal.dto.RoomDiscountInternalSummary;
import com.roomscanner.provider.discount.internal.repository.DiscountPackageRepository;
import com.roomscanner.provider.discount.internal.repository.RoomDiscountRepository;

@Service
@Transactional(readOnly = true)
class DefaultDiscountService implements DiscountApi {

    private static final String ACTIVE = "ACTIVE";

    private final DiscountPackageRepository packages;
    private final RoomDiscountRepository roomDiscounts;

    DefaultDiscountService(DiscountPackageRepository packages, RoomDiscountRepository roomDiscounts) {
        this.packages = packages;
        this.roomDiscounts = roomDiscounts;
    }

    @Override
    public List<DiscountSummary> activePackagesForProvider(UUID providerId) {
        return packages.findByProviderIdAndStatusOrderByNameAsc(providerId, ACTIVE)
            .stream()
            .map(p -> new DiscountSummary(p.getId(), p.getName(), p.getPercent()))
            .toList();
    }

    @Override
    public Map<UUID, DiscountSummary> discountsForRooms(UUID providerId, Collection<UUID> roomIds) {
        if (roomIds.isEmpty()) {
            return Map.of();
        }
        return roomDiscounts.findDiscountsForRooms(roomIds, providerId)
            .stream()
            .collect(Collectors.toMap(RoomDiscountInternalSummary::roomId, DefaultDiscountService::toSummary));
    }

    @Override
    public Optional<DiscountSummary> discountForRoom(UUID providerId, UUID roomId) {
        return roomDiscounts.findDiscountsForRooms(List.of(roomId), providerId)
            .stream()
            .findFirst()
            .map(DefaultDiscountService::toSummary);
    }

    @Override
    @Transactional
    public void setRoomDiscount(UUID providerId, UUID roomId, UUID packageId) {
        packages.findByIdAndProviderIdAndStatus(packageId, providerId, ACTIVE)
            .orElseThrow(() -> new ResponseStatusException(
                HttpStatus.BAD_REQUEST, "Unknown or inactive discount package."));
        // room_id is the id, so save() updates the row if one already exists for this room.
        roomDiscounts.save(new RoomDiscount(roomId, packageId));
    }

    @Override
    @Transactional
    public void clearRoomDiscount(UUID roomId) {
        roomDiscounts.findById(roomId).ifPresent(roomDiscounts::delete);
    }

    private static DiscountSummary toSummary(RoomDiscountInternalSummary row) {
        return new DiscountSummary(row.packageId(), row.packageName(), row.percent());
    }
}
