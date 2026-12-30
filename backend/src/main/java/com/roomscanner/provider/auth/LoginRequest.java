package com.roomscanner.provider.auth;

import com.fasterxml.jackson.annotation.JsonAlias;
import jakarta.validation.constraints.NotBlank;

public record LoginRequest(
        @NotBlank @JsonAlias({"email", "phone", "emailOrPhone"}) String identifier,
        @NotBlank String password) {}
