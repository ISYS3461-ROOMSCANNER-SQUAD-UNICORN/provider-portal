package com.roomscanner.provider.booking.internal.controller;

import com.roomscanner.provider.booking.CustomerBookings;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestController
class CustomerBookingController {
    private final CustomerBookings bookings;

    CustomerBookingController(CustomerBookings bookings) {
        this.bookings = bookings;
    }

    @GetMapping("/partner/v1/bookings/{bookingId}")
    CustomerBookings.Detail find(@PathVariable String bookingId, @RequestParam @NotBlank String customerId) {
        return bookings.find(customerId, bookingId).orElseThrow(NotFound::new);
    }

    @GetMapping("/partner/v1/customers/{customerId}/bookings")
    CustomerBookings.Page list(@PathVariable @NotBlank String customerId,
                               @RequestParam(required = false) UUID providerId,
                               @RequestParam(required = false) String cursor,
                               @RequestParam(defaultValue = "20") @Positive int limit) {
        return bookings.list(customerId, providerId, cursor, limit);
    }

    private static class NotFound extends RuntimeException {}
    record Error(String code, String message, UUID correlationId) {}

    @ExceptionHandler(NotFound.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    Error notFound() {
        return new Error("BOOKING_NOT_FOUND", "No booking was found in the authorized customer scope.", UUID.randomUUID());
    }

    @ExceptionHandler({CustomerBookings.InvalidCursor.class, MethodArgumentTypeMismatchException.class,
            HandlerMethodValidationException.class, MissingServletRequestParameterException.class})
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    Error invalid() {
        return new Error("VALIDATION_FAILED", "Check the customer, provider, cursor and positive limit.", UUID.randomUUID());
    }

    @ExceptionHandler(CustomerBookings.LocationUnavailable.class)
    @ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
    Error unavailable() {
        return new Error("SERVICE_UNAVAILABLE", "Booking location is temporarily unavailable.", UUID.randomUUID());
    }
}
