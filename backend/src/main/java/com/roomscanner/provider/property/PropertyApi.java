package com.roomscanner.provider.property;

import java.util.List;

/** Exposed module interface. Never return JPA entities across module boundaries. */
public interface PropertyApi {
    List<CountrySummary> countries();
    List<BranchSearchSummary> searchBranches(BranchSearchRequest request);
}
