package com.roomscanner.provider.booking.internal.controller;

import com.roomscanner.provider.booking.QuoteApi;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;

@RestController
class QuoteController {
    private final QuoteApi quotes;

    QuoteController(QuoteApi quotes) {
        this.quotes = quotes;
    }

    @PostMapping("/partner/v1/bookings/quote")
    @ResponseStatus(HttpStatus.CREATED)
    QuoteApi.Quote create(@Valid @RequestBody QuoteApi.Request request) {
        return quotes.create(request);
    }

    record Error(String code, String message, UUID correlationId) {}

    @ExceptionHandler(QuoteApi.Rejected.class)
    ResponseEntity<Error> rejected(QuoteApi.Rejected e) {
        return ResponseEntity.status(e.status).body(new Error(e.code, e.getMessage(), UUID.randomUUID()));
    }

    @ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class})
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    Error invalid() {
        return new Error("VALIDATION_FAILED", "Check the room, customer, dates and guest counts.", UUID.randomUUID());
    }
}
