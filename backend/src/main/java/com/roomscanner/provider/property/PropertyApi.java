package com.roomscanner.provider.property;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Exposed module interface. Never return JPA entities across module boundaries. */
public interface PropertyApi {
    List<CountrySummary> countries();
    List<BranchSearchSummary> searchBranches(BranchSearchRequest request);
    boolean branchExists(UUID branchId);
    Optional<BranchCity> branchCity(UUID branchId);
    List<RoomListingSummary> bookableRooms(UUID branchId, int offset, int limit);
    Optional<RoomListingSummary> bookableRoom(UUID roomId);
}
