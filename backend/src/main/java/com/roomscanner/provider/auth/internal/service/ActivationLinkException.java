package com.roomscanner.provider.auth.internal.service;

public class ActivationLinkException extends RuntimeException {
    public ActivationLinkException() {
        super("This activation link is invalid or has expired.");
    }
}
