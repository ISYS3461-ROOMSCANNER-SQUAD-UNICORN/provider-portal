package com.roomscanner.provider.property;

import java.util.List;

/** Exposed module public interface. Never return JPA entities across module boundaries. */
public interface PropertyApi {
    List<CountrySummary> countries();
    List<CitySummary> cities(String countryCode);
    List<BranchSearchSummary> searchBranches(BranchSearchRequest request);
}
