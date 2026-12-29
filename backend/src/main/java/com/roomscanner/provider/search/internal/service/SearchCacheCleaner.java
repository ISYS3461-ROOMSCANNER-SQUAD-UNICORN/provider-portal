package com.roomscanner.provider.search.internal.service;

import com.roomscanner.provider.property.PropertyApi;
import com.roomscanner.provider.property.RoomsChanged;
import com.roomscanner.provider.search.internal.repository.SearchResultCache;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/** Forgets a city's search results when a room there changes (D28). */
@Component
class SearchCacheCleaner {
    private final PropertyApi property;
    private final SearchResultCache cache;

    SearchCacheCleaner(PropertyApi property, SearchResultCache cache) {
        this.property = property;
        this.cache = cache;
    }

    /** After the commit: clearing earlier would let a search store the old rooms again. */
    @TransactionalEventListener(fallbackExecution = true)
    void clear(RoomsChanged change) {
        property.branchCity(change.branchId()).ifPresent(place -> cache.clearCity(place.country(), place.city()));
    }
}
