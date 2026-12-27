package com.roomscanner.provider.search;

import java.time.LocalDate;
import java.util.List;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** What CP sends to SEARCH-01 (contract §5.1). Allowed codes are in §3.6. */
public record SearchProvidersRequest(
        @NotBlank String city,
        @NotNull @Pattern(regexp = "US|CA", message = "must be US or CA") String country,
        String keyword,
        List<@NotNull @Pattern(regexp = "RESORT|HOTEL|MOTEL_HOSTEL|HOMESTAY",
                message = "is not a known provider type") String> providerTypes,
        List<@NotNull @Pattern(regexp = "BUNK_BED|SINGLE_TWIN_BED|DOUBLE_BED",
                message = "is not a known bed type") String> roomBedTypes,
        List<@NotNull @Pattern(regexp = "FREE_WIFI|PRIVATE_BATHROOM|AIR_CONDITIONING|DISABLED_FACILITIES"
                + "|KITCHEN|WASHING_MACHINE|PETS_ALLOWED",
                message = "is not a known service") String> services,
        LocalDate checkIn, LocalDate checkOut,
        String cursor,
        @Min(1) @Max(50) Integer limit) {

    public SearchProvidersRequest {
        providerTypes = providerTypes == null ? List.of() : providerTypes;
        roomBedTypes = roomBedTypes == null ? List.of() : roomBedTypes;
        services = services == null ? List.of() : services;
        limit = limit == null ? 20 : limit;
    }
}