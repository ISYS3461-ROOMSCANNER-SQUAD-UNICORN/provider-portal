package com.roomscanner.provider.property.internal.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.roomscanner.provider.property.internal.domain.RoomListing;

public interface RoomListingRepository extends JpaRepository<RoomListing, UUID> {

    List<RoomListing> findByBranchIdOrderByNameAsc(UUID branchId);

    // The branchId check is the ownership check: a room from another branch simply isn't found.
    Optional<RoomListing> findByIdAndBranchId(UUID id, UUID branchId);
}
