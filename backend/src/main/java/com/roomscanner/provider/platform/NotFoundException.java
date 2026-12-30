package com.roomscanner.provider.platform;

/** The requested thing does not exist. The shared handler turns this into 404. */
public class NotFoundException extends RuntimeException {
    public NotFoundException(String message) { super(message); }
}
