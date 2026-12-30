package com.roomscanner.provider.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterAccountRequest(
        @NotBlank @Size(max = 254, message = "Enter a valid email address.")
        @Pattern(regexp = "^[A-Za-z0-9_-]+@[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)+$", message = "Enter a valid email address.")
        String email,
        @NotBlank String phone,
        @NotBlank @Size(min = 2, max = 2) String countryOfResidence,
        @NotBlank String companyName,
        @NotBlank String address,
        @NotBlank
        @Pattern(regexp = "^(?=.*[A-Z])(?=.*\\d)(?=.*[^A-Za-z0-9]).{8,}$",
                message = "Use at least 8 characters with an uppercase letter, a number and a special character.")
        String password,
        @NotBlank String repeatPassword) {}
