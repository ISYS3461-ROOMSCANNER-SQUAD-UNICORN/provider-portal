package com.roomscanner.provider.booking.internal.controller;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.roomscanner.provider.booking.BookFromCp;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;

@RestController
class BookingController {
    private final BookFromCp bookings;

    BookingController(BookFromCp bookings) {
        this.bookings = bookings;
    }

    @PostMapping("/partner/v1/bookings")
    ResponseEntity<ObjectNode> create(@Valid @RequestBody BookFromCp.Request request) {
        var reply = bookings.create(request);
        return ResponseEntity.status(reply.status()).body(reply.body());
    }

    @ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class})
    ResponseEntity<ObjectNode> invalid() {
        return ResponseEntity.badRequest().body(BookFromCp.Reply.error(
                400, "VALIDATION_FAILED", UUID.randomUUID().toString()).body());
    }
}
