package com.roomscanner.provider.search;

/** Exposed module interface for searching bookable branches. */
public interface SearchApi {
    SearchProvidersResponse searchProviders(SearchProvidersRequest request);
}