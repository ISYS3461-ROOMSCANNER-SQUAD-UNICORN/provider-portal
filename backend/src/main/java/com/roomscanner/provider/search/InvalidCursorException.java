package com.roomscanner.provider.search;

/** CP sent a cursor that we never gave out. */
public class InvalidCursorException extends RuntimeException {
    public InvalidCursorException() { super("cursor is not valid"); }
}