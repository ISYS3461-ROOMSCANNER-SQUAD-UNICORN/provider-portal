package com.roomscanner.provider.auth.internal.controller;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.roomscanner.provider.auth.ActivationRequest;
import com.roomscanner.provider.auth.ActivationResendRequest;
import com.roomscanner.provider.auth.AuthApi;
import com.roomscanner.provider.auth.LoginRequest;
import com.roomscanner.provider.auth.LoginResponse;
import com.roomscanner.provider.auth.RegisterAccountRequest;

@RestController
@RequestMapping("/api/v1/accounts")
class AccountController {
    private final AuthApi auth;

    AccountController(AuthApi auth) { this.auth = auth; }

    @PostMapping("/registrations")
    ResponseEntity<Void> register(@Valid @RequestBody RegisterAccountRequest request) {
        auth.register(request);
        return ResponseEntity.status(HttpStatus.ACCEPTED).build();
    }

    @PostMapping("/activations")
    ResponseEntity<Void> activate(@Valid @RequestBody ActivationRequest request) {
        auth.activate(request);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/activation-resends")
    ResponseEntity<Void> resendActivation(@Valid @RequestBody ActivationResendRequest request) {
        auth.resendActivation(request);
        return ResponseEntity.status(HttpStatus.ACCEPTED).build();
    }

    @PostMapping("/logins")
    ResponseEntity<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(auth.login(request));
    }
}
