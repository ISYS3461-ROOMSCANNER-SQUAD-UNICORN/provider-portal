package com.roomscanner.provider.auth;

import jakarta.validation.constraints.NotBlank;

public record ActivationRequest(@NotBlank String token) {}
