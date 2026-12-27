package com.roomscanner.provider.auth;

import jakarta.validation.constraints.Email;

public record ActivationResendRequest(
        @Email String email,
        String activationToken) {}
