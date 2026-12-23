package com.roomscanner.provider.property.internal.serviceInterface;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.roomscanner.provider.property.internal.dto.BranchInternalSummary;
import com.roomscanner.provider.property.internal.dto.CreateBranchRequest;
import com.roomscanner.provider.property.internal.dto.UpdateBranchRequest;

/** Module-internal interface used by this module's controllers. */
public interface PropertyInternalApi {
    List<BranchInternalSummary> branchesForProvider(UUID providerId);
    Optional<BranchInternalSummary> branchByIdForProvider(UUID providerId, UUID branchId);
    void createBranch(UUID providerId, CreateBranchRequest request);
    void updateBranch(UUID providerId, UUID branchId, UpdateBranchRequest request);
}