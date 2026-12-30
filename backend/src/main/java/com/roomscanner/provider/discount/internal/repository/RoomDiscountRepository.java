package com.roomscanner.provider.discount.internal.repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.roomscanner.provider.discount.internal.domain.RoomDiscount;
import com.roomscanner.provider.discount.internal.dto.RoomDiscountInternalSummary;

public interface RoomDiscountRepository extends JpaRepository<RoomDiscount, UUID> {

    // Joins to the package so one call returns everything the room list/form needs.
    @Query("""
            select new com.roomscanner.provider.discount.internal.repository.RoomDiscountInternalSummary(
                rd.roomId, dp.id, dp.name, dp.percent)
            from RoomDiscount rd
                join DiscountPackage dp on dp.id = rd.packageId
            where rd.roomId in :roomIds
                and dp.providerId = :providerId
            """)
    List<RoomDiscountInternalSummary> findDiscountsForRooms(
        @Param("roomIds") Collection<UUID> roomIds,
        @Param("providerId") UUID providerId
    );
}
