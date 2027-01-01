package com.roomscanner.provider.property.internal.service;

import java.time.ZoneId;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.Map;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import com.roomscanner.provider.discount.DiscountApi;
import com.roomscanner.provider.discount.DiscountSummary;
import com.roomscanner.provider.property.AmenitySummary;
import com.roomscanner.provider.property.BranchCity;
import com.roomscanner.provider.property.BranchSearchRequest;
import com.roomscanner.provider.property.BranchSearchSummary;
import com.roomscanner.provider.property.CitySummary;
import com.roomscanner.provider.property.CountrySummary;
import com.roomscanner.provider.property.PropertyApi;
import com.roomscanner.provider.property.RoomListingSummary;
import com.roomscanner.provider.property.RoomsChanged;
import com.roomscanner.provider.property.RoomsInUse;
import com.roomscanner.provider.property.internal.domain.Amenity;
import com.roomscanner.provider.property.internal.domain.Branch;
import com.roomscanner.provider.property.internal.domain.City;
import com.roomscanner.provider.property.internal.domain.RoomListing;
import com.roomscanner.provider.property.internal.dto.BranchInternalSummary;
import com.roomscanner.provider.property.internal.dto.CreateBranchRequest;
import com.roomscanner.provider.property.internal.dto.CreateRoomRequest;
import com.roomscanner.provider.property.internal.dto.RoomListingInternalSummary;
import com.roomscanner.provider.property.internal.dto.UpdateBranchRequest;
import com.roomscanner.provider.property.internal.dto.UpdateRoomRequest;
import com.roomscanner.provider.property.internal.repository.AmenityRepository;
import com.roomscanner.provider.property.internal.repository.BranchRepository;
import com.roomscanner.provider.property.internal.repository.BranchSearchRepository;
import com.roomscanner.provider.property.internal.repository.CityRepository;
import com.roomscanner.provider.property.internal.repository.CountryRepository;
import com.roomscanner.provider.property.internal.repository.RoomListingReader;
import com.roomscanner.provider.property.internal.repository.RoomListingRepository;
import com.roomscanner.provider.property.internal.serviceInterface.PropertyInternalApi;
import com.roomscanner.provider.search.RoomSummary;

@Service
@Transactional(readOnly = true)
class DefaultPropertyService implements PropertyApi, PropertyInternalApi {

    private final CountryRepository countries;
    private final CityRepository cities;
    private final BranchRepository branches;
    private final AmenityRepository amenities;
    private final RoomListingRepository roomListings;
    private final DiscountApi discountApi;

    private final BranchSearchRepository branchSearch;
    private final RoomListingReader rooms;

    private final RoomsInUse roomsInUse;
    private final TransactionTemplate mainTransactions;
    private final ApplicationEventPublisher events;

    DefaultPropertyService(
        CountryRepository countries,
        CityRepository cities,
        BranchRepository branches,
        AmenityRepository amenities,
        RoomListingRepository roomListings,
        DiscountApi discountApi,

        BranchSearchRepository branchSearch,
        RoomListingReader rooms,

        RoomsInUse roomsInUse,
        @Qualifier("transactionManager") PlatformTransactionManager mainTransactionManager,
        ApplicationEventPublisher events
    ) {
        this.countries = countries;
        this.cities = cities;
        this.branches = branches;
        this.amenities = amenities;
        this.roomListings = roomListings;
        this.discountApi = discountApi;

        this.branchSearch = branchSearch;
        this.rooms = rooms;

        this.roomsInUse = roomsInUse;
        this.mainTransactions = new TransactionTemplate(mainTransactionManager);
        this.events = events;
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

    // --- Amenity ---
    @Override
    public List<AmenitySummary> amenities() {
        return amenities.findAllByOrderByLabelAsc()
            .stream()
            .map(amenity -> new AmenitySummary(amenity.getCode(), amenity.getLabel()))
            .toList();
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
        updateSearch(branchId);
    }

    // Helper: Call at the end of any save that changes what CP can search for
    private void updateSearch(UUID branchId) {
        roomListings.rebuildSearchText(branchId);
        events.publishEvent(new RoomsChanged(branchId)); // Search forgets its saved results after the commit
    }

    // --- Room listing ---
    // Helper: Convert RoomListing to RoomListingInternalSummary
    private RoomListingInternalSummary toRoomListingInternalSummary(
        RoomListing room, 
        DiscountSummary discount
    ) {
        return new RoomListingInternalSummary(
            room.getId(),
            room.getName(),
            room.getBedType(),
            room.getCapacity(),
            room.getPricePerNight(),
            room.getQuantity(),
            room.getDescription(),
            0, // TODO: count room_image rows once photo upload exists
            room.getAmenities().stream()
                .map(amenity -> new AmenitySummary(amenity.getCode(), amenity.getLabel()))
                .sorted((a, b) -> a.label().compareTo(b.label()))
                .toList(),
            discount
        );
    }

    // Helper: Convert amentity codes set to set of Amenity entities
    private Set<Amenity> amenitiesByCode(Set<String> codes) {
        Set<Amenity> found = new HashSet<>(amenities.findAllById(codes));
        if (found.size() != codes.size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown amenity code.");
        }
        return found;
    }

    // Helper: Assign / unassign room listing - discount package
    private void applyDiscount(UUID providerId, UUID roomId, UUID discountPackageId) {
        if (discountPackageId == null) {
            discountApi.clearRoomDiscount(roomId);
        } else {
            discountApi.setRoomDiscount(providerId, roomId, discountPackageId);
        }
    }

    @Override
    public List<RoomListingInternalSummary> roomListingsForBranch(UUID providerId, UUID branchId) {
        // Check if branch exists
        branches.findByIdAndProviderId(branchId, providerId)
            .orElseThrow(() -> new ResponseStatusException(
                HttpStatus.NOT_FOUND, "Branch not found."
        ));
        
        // Get listings info (type RoomListing)
        List<RoomListing> roomListingList = roomListings.findByBranchIdOrderByNameAsc(branchId);
        
        // Get listings's discount info (type DiscountSummary)
        List<UUID> roomIds = roomListingList.stream().map(RoomListing::getId).toList();
        Map<UUID, DiscountSummary> discounts = discountApi.discountsForRooms(providerId, roomIds);

        // Convert to RoomListingInternalSummary and return
        return roomListingList.stream()
            .map(room -> toRoomListingInternalSummary(room, discounts.get(room.getId())))
            .toList();
    }

    @Override
    public Optional<RoomListingInternalSummary> roomListingByIdForBranch(UUID providerId, UUID branchId, UUID roomId) {
        // Check if branch exists
        branches.findByIdAndProviderId(branchId, providerId)
            .orElseThrow(() -> new ResponseStatusException(
                HttpStatus.NOT_FOUND, "Branch not found."
        ));

        // Get the listing, and build the summary only if it exists
        return roomListings.findByIdAndBranchId(roomId, branchId)
            .map(room -> toRoomListingInternalSummary(
                room,
                discountApi.discountForRoom(providerId, roomId).orElse(null)
            ));
    }

    @Override
    @Transactional
    public void createRoomListing(UUID providerId, UUID branchId, CreateRoomRequest request) {
        // Check if branch exists
        branches.findByIdAndProviderId(branchId, providerId)
            .orElseThrow(() -> new ResponseStatusException(
                HttpStatus.NOT_FOUND, "Branch not found."
        ));

        RoomListing room = new RoomListing(
            branchId,
            request.name(),
            request.bedType(),
            request.quantity(),
            request.capacity(),
            request.pricePerNight(),
            "USD",
            request.description(),
            null, // providerCategory: not collected by this form yet
            true  // providerBookable: a newly created room is bookable right away
        );
        room.setAmenities(amenitiesByCode(request.amenityCodes()));
        roomListings.saveAndFlush(room); // flush so the room has an id before the discount is set

        applyDiscount(providerId, room.getId(), request.discountPackageId());
        updateSearch(branchId);
    }

    @Override
    @Transactional(propagation = Propagation.NEVER)
    public void updateRoomListing(UUID providerId, UUID branchId, UUID roomId, UpdateRoomRequest request) {
        // Check if branch exists
        Branch branch = branches.findByIdAndProviderId(branchId, providerId)
            .orElseThrow(() -> new ResponseStatusException(
                HttpStatus.NOT_FOUND, "Branch not found."
            ));

        // Check if listing exists
        roomListings.findByIdAndBranchId(roomId, branchId)
            .orElseThrow(() -> new ResponseStatusException(
                HttpStatus.NOT_FOUND, "Room not found."
            ));
        
        // Get branch's city for changeQuality below
        City city = cities.findById(branch.getCityId())
            .orElseThrow(() -> new IllegalStateException("Branch " + branchId + " has no city."));
        
        // For booking: Update roomsInUse's quantity (max bookings for this listing at a time)
        try {
            roomsInUse.changeQuantity(
                city.getCountryCode(),
                roomId,
                ZoneId.of(city.getTimeZone()),
                request.quantity(),
                () -> mainTransactions.executeWithoutResult(status ->
                    doRoomListingUpdate(providerId, branchId, roomId, request)) // Start updating listing DB if successful
            );
        // Error: current active bookings exceed new quantity
        } catch (RoomsInUse.InUse inUse) {
            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "ROOM_HAS_UPCOMING_BOOKINGS: lower the quantity only when enough upcoming bookings finish or are cancelled."
            );
        }
    }

    // Helper: update the actual DB room listing
    // Note: Runs inside its own fresh Main transaction, opened by RoomsInUse.changeQuantity callback
    //       above once booking has confirmed the new quantity covers what's already booked.
    private void doRoomListingUpdate(UUID providerId, UUID branchId, UUID roomId, UpdateRoomRequest request) {
        RoomListing roomListing = roomListings.findByIdAndBranchId(roomId, branchId)
            .orElseThrow(() -> new ResponseStatusException(
                HttpStatus.NOT_FOUND, "Room not found."
            ));
        
        roomListing.setName(request.name());
        roomListing.setBedType(request.bedType());
        roomListing.setPricePerNight(request.pricePerNight());
        roomListing.setQuantity(request.quantity());
        roomListing.setCapacity(request.capacity());
        roomListing.setDescription(request.description());
        roomListing.setAmenities(amenitiesByCode(request.amenityCodes()));

        // Assign discount package to room listing
        applyDiscount(providerId, roomListing.getId(), request.discountPackageId());
        updateSearch(branchId);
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
