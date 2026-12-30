package com.roomscanner.provider.auth.internal.controller;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.roomscanner.provider.auth.AuthApi;
import com.roomscanner.provider.auth.LoginRequest;
import com.roomscanner.provider.auth.LoginResponse;

@RestController
@RequestMapping("/api/v1/auth")
class AuthController {
    private final AuthApi auth;

    AuthController(AuthApi auth) { this.auth = auth; }

    @PostMapping("/login")
    ResponseEntity<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(auth.login(request));
    }
}
