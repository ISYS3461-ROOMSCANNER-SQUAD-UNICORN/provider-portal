package com.roomscanner.provider.property.internal.dto;

import jakarta.validation.constraints.NotBlank;

public record UpdateBranchRequest (
    @NotBlank String name,
    @NotBlank String address
) {
    public UpdateBranchRequest {
        name = name == null ? null : name.trim();
        address = address == null ? null : address.trim();
    }
}
