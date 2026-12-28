package com.roomscanner.provider.property.internal.service;

import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.roomscanner.provider.property.BranchSearchRequest;
import com.roomscanner.provider.property.BranchSearchSummary;
import com.roomscanner.provider.property.CountrySummary;
import com.roomscanner.provider.property.PropertyApi;
import com.roomscanner.provider.property.internal.repository.BranchSearchRepository;
import com.roomscanner.provider.property.internal.repository.CountryRepository;

@Service
@Transactional(readOnly = true)
class DefaultPropertyService implements PropertyApi {
    private final CountryRepository countries;
    private final BranchSearchRepository branches;

    DefaultPropertyService(CountryRepository countries, BranchSearchRepository branches) {
        this.countries = countries;
        this.branches = branches;
    }

    @Override
    public List<CountrySummary> countries() {
        return countries.findAllByOrderByNameAsc().stream()
                .map(country -> new CountrySummary(country.getCode(), country.getName())).toList();
    }

    @Override
    public List<BranchSearchSummary> searchBranches(BranchSearchRequest request) {
        return branches.search(request);
    }
}