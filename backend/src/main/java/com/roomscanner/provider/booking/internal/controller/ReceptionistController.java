package com.roomscanner.provider.booking.internal.controller;

import com.roomscanner.provider.booking.CustomerBookings.Detail;
import com.roomscanner.provider.booking.internal.service.ReceptionistBookings;
import com.roomscanner.provider.booking.internal.service.ReceptionistBookings.Decision;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.security.Principal;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/bookings")
class ReceptionistController {
    record Command(@NotNull Decision decision) {}
    private final ReceptionistBookings bookings;

    ReceptionistController(ReceptionistBookings bookings) {
        this.bookings = bookings;
    }

    static UUID provider(Principal principal) {
        try {
            return UUID.fromString(principal.getName());
        } catch (IllegalArgumentException invalid) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Provider identity required");
        }
    }

    record FormToken(String header, String token) {}

    @GetMapping("/form-token")
    FormToken formToken(org.springframework.security.web.csrf.CsrfToken token) {
        return new FormToken(token.getHeaderName(), token.getToken());
    }

    @GetMapping
    java.util.List<ReceptionistBookings.Entry> list(Principal principal) {
        return bookings.list(provider(principal));
    }

    @PostMapping("/{id}/archive")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void archive(Principal principal, @PathVariable String id) {
        bookings.archive(provider(principal), id);
    }

    @GetMapping("/{id}")
    Detail detail(Principal principal, @PathVariable String id) {
        return bookings.get(provider(principal), id);
    }

    @PostMapping("/{id}/decision")
    Detail decide(Principal principal, @PathVariable String id, @Valid @RequestBody Command command) {
        return bookings.decide(provider(principal), id, command.decision());
    }
}
