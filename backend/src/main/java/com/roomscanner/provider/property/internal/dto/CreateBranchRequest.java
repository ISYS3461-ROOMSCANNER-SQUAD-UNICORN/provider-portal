package com.roomscanner.provider.property.internal.dto;

import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record CreateBranchRequest (
    @NotBlank String name,
    @NotBlank String address,
    @NotNull UUID cityId
) {}
