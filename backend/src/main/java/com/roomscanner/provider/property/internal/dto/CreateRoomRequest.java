package com.roomscanner.provider.property.internal.dto;

import java.util.Set;
import java.util.UUID;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record CreateRoomRequest(
    @NotBlank String name,
    @NotNull @Pattern(regexp = "BUNK_BED|SINGLE_TWIN_BED|DOUBLE_BED") String bedType,
    @NotNull @Min(100) Integer pricePerNight, // cents, so 100 = $1.00
    @NotNull @Min(1) Integer quantity,
    @NotNull @Min(1) Integer capacity,
    String description,
    Set<String> amenityCodes,
    UUID discountPackageId // null means "no discount"
) {
    public CreateRoomRequest {
        name = name == null ? null : name.trim();
        description = description == null ? null : description.trim();
        amenityCodes = amenityCodes == null ? Set.of() : amenityCodes;
    }
}
