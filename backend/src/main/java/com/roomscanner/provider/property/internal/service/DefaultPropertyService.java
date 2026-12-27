package com.roomscanner.provider.property.internal.service;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.roomscanner.provider.property.BranchCity;
import com.roomscanner.provider.property.BranchSearchRequest;
import com.roomscanner.provider.property.BranchSearchSummary;
import com.roomscanner.provider.property.CountrySummary;
import com.roomscanner.provider.property.PropertyApi;
import com.roomscanner.provider.property.RoomListingSummary;
import com.roomscanner.provider.property.internal.repository.BranchSearchRepository;
import com.roomscanner.provider.property.internal.repository.CountryRepository;
import com.roomscanner.provider.property.internal.repository.RoomListingReader;

@Service
@Transactional(readOnly = true)
class DefaultPropertyService implements PropertyApi {
    private final CountryRepository countries;
    private final BranchSearchRepository branches;
    private final RoomListingReader rooms;

    DefaultPropertyService(CountryRepository countries, BranchSearchRepository branches,
            RoomListingReader rooms) {
        this.countries = countries;
        this.branches = branches;
        this.rooms = rooms;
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

    @Override
    public boolean branchExists(UUID branchId) { return rooms.branchExists(branchId); }

    @Override
    public Optional<BranchCity> branchCity(UUID branchId) { return rooms.branchCity(branchId); }

    @Override
    public List<RoomListingSummary> bookableRooms(UUID branchId, int offset, int limit) {
        return rooms.inBranch(branchId, offset, limit);
    }

    @Override
    public Optional<RoomListingSummary> bookableRoom(UUID roomId) { return rooms.find(roomId); }
}