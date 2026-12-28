package com.roomscanner.provider.platform;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** CP gave no usable answer. The browser gets 503 (contract §3.5); the real reason goes to our log only. */
public class CpUnavailableException extends ResponseStatusException {
    public CpUnavailableException(Throwable cause) {
        super(HttpStatus.SERVICE_UNAVAILABLE, "Customer Portal isn't responding right now.", cause);
    }
}
