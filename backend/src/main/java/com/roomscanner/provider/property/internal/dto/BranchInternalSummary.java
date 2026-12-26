package com.roomscanner.provider.property.internal.dto;

import java.time.OffsetDateTime;
import java.util.UUID;

public record BranchInternalSummary(
    UUID id,
    UUID providerId,
    String name,
    String address,
    UUID cityId,
    OffsetDateTime createdAt,
    String cityName,
    String countryCode,
    String countryName,
    String timeZone
) {}