package com.roomscanner.provider.platform;

/** A request field broke a rule. The shared handler turns this into 400 VALIDATION_FAILED. */
public class InvalidFieldException extends RuntimeException {
    private final String field;

    public InvalidFieldException(String field, String message) {
        super(message);
        this.field = field;
    }

    public String field() { return field; }
}