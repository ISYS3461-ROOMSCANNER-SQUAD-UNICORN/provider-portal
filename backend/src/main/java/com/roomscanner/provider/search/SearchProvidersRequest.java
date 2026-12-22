package com.roomscanner.provider.search;

import java.time.LocalDate;
import java.util.List;

/** What CP sends to SEARCH-01 (contract §5.1). */
public record SearchProvidersRequest(
        String city, String country, String keyword,
        List<String> providerTypes, List<String> roomBedTypes, List<String> services,
        LocalDate checkIn, LocalDate checkOut,
        String cursor, Integer limit) {

    public SearchProvidersRequest {
        providerTypes = providerTypes == null ? List.of() : providerTypes;
        roomBedTypes = roomBedTypes == null ? List.of() : roomBedTypes;
        services = services == null ? List.of() : services;
        limit = limit == null ? 20 : limit;
    }
}