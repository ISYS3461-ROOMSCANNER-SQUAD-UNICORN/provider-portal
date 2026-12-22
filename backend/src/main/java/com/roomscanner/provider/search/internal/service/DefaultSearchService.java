package com.roomscanner.provider.search.internal.service;

import java.util.List;
import org.springframework.stereotype.Service;
import com.roomscanner.provider.property.BranchSearchRequest;
import com.roomscanner.provider.property.BranchSearchSummary;
import com.roomscanner.provider.property.PropertyApi;
import com.roomscanner.provider.search.Money;
import com.roomscanner.provider.search.ProviderSummary;
import com.roomscanner.provider.search.SearchApi;
import com.roomscanner.provider.search.SearchProvidersRequest;
import com.roomscanner.provider.search.SearchProvidersResponse;
import com.roomscanner.provider.platform.InvalidFieldException;

@Service
class DefaultSearchService implements SearchApi {
    private final PropertyApi property;

    DefaultSearchService(PropertyApi property) { this.property = property; }

    @Override
    public SearchProvidersResponse searchProviders(SearchProvidersRequest request) {
        checkStayDates(request);
        int offset = PageCursor.decode(request.cursor());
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
    /** Dates come as a pair. They do not change the free-room count until Sprint 2. */
    private void checkStayDates(SearchProvidersRequest request) {
        var checkIn = request.checkIn();
        var checkOut = request.checkOut();
        if (checkIn == null && checkOut == null) return;
        if (checkIn == null) throw new InvalidFieldException("checkIn", "must be sent together with checkOut");
        if (checkOut == null) throw new InvalidFieldException("checkOut", "must be sent together with checkIn");
        if (!checkOut.isAfter(checkIn)) throw new InvalidFieldException("checkOut", "must be after checkIn");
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