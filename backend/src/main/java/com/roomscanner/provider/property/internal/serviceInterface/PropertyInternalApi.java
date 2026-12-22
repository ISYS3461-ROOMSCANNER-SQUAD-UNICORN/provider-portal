package com.roomscanner.provider.property.internal.serviceInterface;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.roomscanner.provider.property.internal.dto.BranchInternalSummary;
import com.roomscanner.provider.property.internal.dto.CreateBranchRequest;

/** Module-internal interface used by this module's controllers. */
public interface PropertyInternalApi {
    List<BranchInternalSummary> branchesForProvider(UUID providerId);
    Optional<BranchInternalSummary> branchById(UUID branchId);
    void createBranch(UUID providerId, CreateBranchRequest request);
}