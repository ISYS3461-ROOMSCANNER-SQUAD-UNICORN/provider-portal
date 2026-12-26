package com.roomscanner.provider.property;

import java.util.UUID;

/** Public reference data for the two service countries selected in M1. */
public record CitySummary(
    UUID id,
    String countryCode,
    String name,
    String timeZone
) {}
