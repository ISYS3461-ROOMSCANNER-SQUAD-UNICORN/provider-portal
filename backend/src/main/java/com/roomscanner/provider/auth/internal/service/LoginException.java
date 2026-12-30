package com.roomscanner.provider.auth.internal.service;

public class LoginException extends RuntimeException {
    private final boolean locked;

    public LoginException(String message, boolean locked) {
        super(message);
        this.locked = locked;
    }

    public boolean locked() { return locked; }
}
