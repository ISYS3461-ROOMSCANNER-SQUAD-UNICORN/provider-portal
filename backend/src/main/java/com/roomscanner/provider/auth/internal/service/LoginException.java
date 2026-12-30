package com.roomscanner.provider.auth.internal.service;

public class LoginException extends RuntimeException {
    private final String code;

    private LoginException(String code, String message) {
        super(message);
        this.code = code;
    }

    static LoginException wrongDetails() {
        return new LoginException("AUTHENTICATION_FAILED", "Email, phone or password is wrong");
    }

    static LoginException locked() {
        return new LoginException("ACCOUNT_LOCKED", "Too many attempts. Try again in 15 minutes.");
    }

    static LoginException notActivated() {
        return new LoginException("ACTIVATION_REQUIRED", "Activate your account first.");
    }

    public String code() { return code; }
}
