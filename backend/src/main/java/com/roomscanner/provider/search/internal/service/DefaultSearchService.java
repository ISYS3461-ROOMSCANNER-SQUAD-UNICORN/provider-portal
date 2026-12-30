package com.roomscanner.provider.search.internal.service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import com.roomscanner.provider.property.BranchSearchRequest;
import com.roomscanner.provider.property.BranchSearchSummary;
import com.roomscanner.provider.property.PropertyApi;
import com.roomscanner.provider.property.RoomListingSummary;
import com.roomscanner.provider.property.RoomsInUse;
import com.roomscanner.provider.search.BranchRoomsRequest;
import com.roomscanner.provider.search.BranchRoomsResponse;
import com.roomscanner.provider.search.Money;
import com.roomscanner.provider.search.ProviderSummary;
import com.roomscanner.provider.search.RoomDetails;
import com.roomscanner.provider.search.RoomDetailsRequest;
import com.roomscanner.provider.search.RoomSummary;
import com.roomscanner.provider.search.SearchApi;
import com.roomscanner.provider.search.SearchProvidersRequest;
import com.roomscanner.provider.search.SearchProvidersResponse;
import com.roomscanner.provider.search.internal.repository.SearchResultCache;
import com.roomscanner.provider.platform.InvalidFieldException;
import com.roomscanner.provider.platform.NotFoundException;

@Service
class DefaultSearchService implements SearchApi {
    private final PropertyApi property;
    private final RoomsInUse roomsInUse;
    private final SearchResultCache cache;

    DefaultSearchService(PropertyApi property, RoomsInUse roomsInUse, SearchResultCache cache) {
        this.property = property;
        this.roomsInUse = roomsInUse;
        this.cache = cache;
    }

    @Override
    public SearchProvidersResponse searchProviders(SearchProvidersRequest request) {
        checkStayDates(request.checkIn(), request.checkOut());
        int offset = PageCursor.decode(request.cursor());
        return cache.get(request, () -> findPage(request, offset));
    }

    private SearchProvidersResponse findPage(SearchProvidersRequest request, int offset) {
        int limit = request.limit();
        // One extra row tells us whether there is a next page.
        List<BranchSearchSummary> found = property.searchBranches(new BranchSearchRequest(
                request.city(), request.country(), request.keyword(),
                request.providerTypes(), request.roomBedTypes(), request.services(),
                offset, limit + 1));

        boolean hasNextPage = found.size() > limit;
        List<ProviderSummary> page = found.stream().limit(limit).map(this::toSummary).toList();
        return new SearchProvidersResponse(page, hasNextPage ? PageCursor.encode(offset + limit) : null);
    }

    @Override
    public BranchRoomsResponse branchRooms(String branchId, BranchRoomsRequest request) {
        checkStayDates(request.checkIn(), request.checkOut());
        int offset = PageCursor.decode(request.cursor());
        int limit = request.limit();
        UUID branch = idOrNotFound(branchId, "Branch not found");
        if (!property.branchExists(branch)) throw new NotFoundException("Branch not found");

        // Full rooms are skipped while the page fills, so CP never gets a short page with more to come.
        // The cursor is a place in the branch's whole room list, so a room that fills up between
        // two pages does not shift the next one.
        List<RoomSummary> page = new ArrayList<>();
        int position = offset;
        while (true) {
            List<RoomListingSummary> batch = property.bookableRooms(branch, position, limit + 1);
            for (RoomListingSummary room : batch) {
                int free = availableQuantity(room, request.checkIn(), request.checkOut());
                if (free > 0) {
                    if (page.size() == limit) return new BranchRoomsResponse(page, PageCursor.encode(position));
                    page.add(toSummary(room, free));
                }
                position++;
            }
            if (batch.size() <= limit) return new BranchRoomsResponse(page, null);
        }
    }

    @Override
    public RoomDetails roomDetails(String roomId, RoomDetailsRequest request) {
        checkStayDates(request.checkIn(), request.checkOut());
        RoomListingSummary room = property.bookableRoom(idOrNotFound(roomId, "Room not found"))
                .orElseThrow(() -> new NotFoundException("Room not found"));
        // TODO #177: discountPolicyId comes from the Discount module, which does not exist yet (C2.5).
        return new RoomDetails(
                room.roomId(), room.providerId(), room.city(), room.branchAddress(), room.description(),
                room.name(), room.bedType(), availableQuantity(room, request.checkIn(), request.checkOut()),
                Money.usdFromCents(room.pricePerNightCents()), room.imageUrls(), room.amenities(), null);
    }

    /** Bookings and live holds only count against a stay (D11), so without dates this is the listing's total. */
    private int availableQuantity(RoomListingSummary room, LocalDate checkIn, LocalDate checkOut) {
        if (checkIn == null) return room.quantity();
        return roomsInUse.freeRooms(room.country(), room.roomId(), checkIn, checkOut, room.quantity());
    }

    /** IDs are plain text to CP, so one we could never have made is simply unknown. */
    private static UUID idOrNotFound(String id, String message) {
        try {
            return UUID.fromString(id);
        } catch (IllegalArgumentException notOurs) {
            throw new NotFoundException(message);
        }
    }

    /** Dates come as a pair. SEARCH-01 checks them but still counts every room as free. */
    private static void checkStayDates(LocalDate checkIn, LocalDate checkOut) {
        if (checkIn == null && checkOut == null) return;
        if (checkIn == null) throw new InvalidFieldException("checkIn", "must be sent together with checkOut");
        if (checkOut == null) throw new InvalidFieldException("checkOut", "must be sent together with checkIn");
        if (!checkOut.isAfter(checkIn)) throw new InvalidFieldException("checkOut", "must be after checkIn");
    }

    private static RoomSummary toSummary(RoomListingSummary room, int free) {
        return new RoomSummary(room.roomId(), room.name(), room.bedType(), free,
                Money.usdFromCents(room.pricePerNightCents()), room.imageUrls(), room.amenities());
    }

    private ProviderSummary toSummary(BranchSearchSummary branch) {
        // TODO #140: providerName and logoUrl come from ProfileApi, which does not exist yet.
        return new ProviderSummary(
                branch.providerId(), null, branch.branchId(), branch.branchName(), branch.branchAddress(),
                branch.accommodationType(), branch.city(), branch.country(), null,
                Money.usdFromCents(branch.startingPriceCents()), branch.amenities(),
                branch.availableRoomQuantity(), branch.bedTypes());
    }
}