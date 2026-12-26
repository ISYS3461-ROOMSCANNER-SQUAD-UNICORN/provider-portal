package com.roomscanner.provider.search;

import com.roomscanner.provider.platform.InvalidFieldException;

/** CP sent a cursor that we never gave out. */
public class InvalidCursorException extends InvalidFieldException {
    public InvalidCursorException() { super("cursor", "is not valid"); }
}