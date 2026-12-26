package com.roomscanner.provider.property.internal.dto;

import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record UpdateBranchRequest (
    @NotBlank String name,
    @NotBlank String address,
    @NotNull UUID cityId
) {
    public UpdateBranchRequest {
        name = name == null ? null : name.trim();
        address = address == null ? null : address.trim();
    }
}
