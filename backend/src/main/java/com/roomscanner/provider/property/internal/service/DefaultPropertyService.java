package com.roomscanner.provider.property.internal.service;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.roomscanner.provider.property.BranchCity;
import com.roomscanner.provider.property.BranchSearchRequest;
import com.roomscanner.provider.property.BranchSearchSummary;
import com.roomscanner.provider.property.CitySummary;
import com.roomscanner.provider.property.CountrySummary;
import com.roomscanner.provider.property.PropertyApi;
import com.roomscanner.provider.property.RoomListingSummary;
import com.roomscanner.provider.property.internal.domain.Branch;
import com.roomscanner.provider.property.internal.domain.City;
import com.roomscanner.provider.property.internal.dto.BranchInternalSummary;
import com.roomscanner.provider.property.internal.dto.CreateBranchRequest;
import com.roomscanner.provider.property.internal.dto.UpdateBranchRequest;
import com.roomscanner.provider.property.internal.repository.BranchRepository;
import com.roomscanner.provider.property.internal.repository.BranchSearchRepository;
import com.roomscanner.provider.property.internal.repository.CityRepository;
import com.roomscanner.provider.property.internal.repository.CountryRepository;
import com.roomscanner.provider.property.internal.repository.RoomListingReader;
import com.roomscanner.provider.property.internal.serviceInterface.PropertyInternalApi;

@Service
@Transactional(readOnly = true)
class DefaultPropertyService implements PropertyApi, PropertyInternalApi {

    private final CountryRepository countries;
    private final CityRepository cities;
    private final BranchRepository branches;
    private final BranchSearchRepository branchSearch;
    private final RoomListingReader rooms;

    DefaultPropertyService(
        CountryRepository countries,
        CityRepository cities,
        BranchRepository branches,
        BranchSearchRepository branchSearch,
        RoomListingReader rooms
    ) {
        this.countries = countries;
        this.cities = cities;
        this.branches = branches;
        this.branchSearch = branchSearch;
        this.rooms = rooms;
    }

    // --- Country ---
    @Override
    public List<CountrySummary> countries() {
        return countries.findAllByOrderByNameAsc()
            .stream()
            .map(country -> new CountrySummary(
                country.getCode(),
                country.getName()
            )).toList();
    }

    // --- City ---
    @Override
    public List<CitySummary> cities(String countryCode) {
        return cities.findByCountryCodeOrderByNameAsc(countryCode)
            .stream()
            .map(city -> new CitySummary(
                city.getId(),
                city.getCountryCode(),
                city.getName(),
                city.getTimeZone()
            )).toList();
    }

    // --- Branch ---
    @Override
    public List<BranchInternalSummary> branchesForProvider(UUID providerId) {
        return branches.findBranchesByProviderId(providerId);
    }

    @Override
    public Optional<BranchInternalSummary> branchByIdForProvider(UUID providerId, UUID branchId) {
        return branches.findBranchByIdAndProviderId(providerId, branchId);
    }

    @Override
    @Transactional
    public void createBranch(UUID providerId, CreateBranchRequest request) {
        cities.findById(request.cityId())
            .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Unknown city ID."));
        
        Branch branch = new Branch(
            providerId,
            request.name(),
            request.address(),
            request.cityId()
        );

        branches.save(branch);
    }

    @Override
    @Transactional
    public void updateBranch(UUID providerId, UUID branchId, UpdateBranchRequest request) {
        // Get editing branch
        Branch branch = branches.findByIdAndProviderId(branchId, providerId)
            .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Branch not found."));
        
        // City change check: can't change if branch has room listings
        if (!request.cityId().equals(branch.getCityId())) {
            // Get summary DTO containing .hasRoomListings
            BranchInternalSummary branchSummary =
                branches.findBranchByIdAndProviderId(providerId, branchId)
                    .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Branch not found."
                    ));
            // Branch has room listings
            if (branchSummary.hasRoomListings()) {
                throw new ResponseStatusException(
                    HttpStatus.CONFLICT, 
                    "This branch has rooms, so its city can't change."
                );
            }
        }
        
        branch.setName(request.name());
        branch.setAddress(request.address());
        branch.setCityId(request.cityId());
    }

    @Override
    public List<BranchSearchSummary> searchBranches(BranchSearchRequest request) {
        return branchSearch.search(request);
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
