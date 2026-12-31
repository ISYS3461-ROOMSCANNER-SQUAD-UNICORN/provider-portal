package com.roomscanner.provider.property.internal.serviceInterface;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.roomscanner.provider.property.internal.dto.BranchInternalSummary;
import com.roomscanner.provider.property.internal.dto.CreateBranchRequest;
import com.roomscanner.provider.property.internal.dto.UpdateBranchRequest;
import com.roomscanner.provider.property.internal.dto.CreateRoomRequest;
import com.roomscanner.provider.property.internal.dto.UpdateRoomRequest;
import com.roomscanner.provider.property.internal.dto.RoomListingInternalSummary;

/** Module-internal interface used by this module's controllers. */
public interface PropertyInternalApi {
    // -- Branch --
    List<BranchInternalSummary> branchesForProvider(UUID providerId);
    Optional<BranchInternalSummary> branchByIdForProvider(UUID providerId, UUID branchId);
    void createBranch(UUID providerId, CreateBranchRequest request);
    void updateBranch(UUID providerId, UUID branchId, UpdateBranchRequest request);

    // -- Room listing --
    List<RoomListingInternalSummary> roomListingsForBranch(UUID providerId, UUID branchId);
    Optional<RoomListingInternalSummary> roomListingByIdForBranch(UUID providerId, UUID branchId, UUID roomListingId);
    void createRoomListing(UUID providerId, UUID branchId, CreateRoomRequest request);
    void updateRoomListing(UUID providerId, UUID branchId, UUID roomListingId, UpdateRoomRequest request);
    void archiveRoomListing(UUID providerId, UUID branchId, UUID roomListingId);
}