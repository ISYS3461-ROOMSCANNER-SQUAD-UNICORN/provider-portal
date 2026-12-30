package com.roomscanner.provider.property.internal.controller;

import java.security.Principal;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.roomscanner.provider.property.internal.dto.CreateRoomRequest;
import com.roomscanner.provider.property.internal.dto.RoomListingInternalSummary;
import com.roomscanner.provider.property.internal.dto.UpdateRoomRequest;
import com.roomscanner.provider.property.internal.serviceInterface.PropertyInternalApi;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/properties/branches/{branchId}/rooms")
class RoomListingController {

    private final PropertyInternalApi internalProperty;

    RoomListingController(PropertyInternalApi internalProperty) {
        this.internalProperty = internalProperty;
    }

    private static UUID provider(Principal principal) {
        try {
            return UUID.fromString(principal.getName());
        } catch (IllegalArgumentException invalid) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Provider identity required");
        }
    }

    // Get all room listings of a provider's branch
    @GetMapping
    List<RoomListingInternalSummary> roomListings(Principal principal, @PathVariable UUID branchId) {
        return internalProperty.roomListingsForBranch(provider(principal), branchId);
    }

    // Get 1 room listing of a provider's branch
    @GetMapping("/{roomListingId}")
    RoomListingInternalSummary roomListing(Principal principal, @PathVariable UUID branchId, @PathVariable UUID roomListingId) {
        return internalProperty.roomListingByIdForBranch(provider(principal), branchId, roomListingId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Room listing not found."));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.NO_CONTENT) // 204: no json for client to parse (see request in frontend /shared/api/client.js)
    void createRoomListing(
        Principal principal, 
        @PathVariable UUID branchId, 
        @Valid @RequestBody CreateRoomRequest request
    ) {
        internalProperty.createRoomListing(provider(principal), branchId, request);
    }

    @PutMapping("/{roomListingId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void updateRoomListing(
        Principal principal,
        @PathVariable UUID branchId,
        @PathVariable UUID roomListingId,
        @Valid @RequestBody UpdateRoomRequest request
    ) {
        internalProperty.updateRoomListing(provider(principal), branchId, roomListingId, request);
    }

    // // TODO: should answer 409 ROOM_HAS_UPCOMING_BOOKINGS once booking is implemented (see service).
    // @PostMapping("/{roomId}/archive")
    // @ResponseStatus(HttpStatus.NO_CONTENT)
    // void archiveRoom(@PathVariable UUID branchId, @PathVariable UUID roomId) {
    //     internalProperty.archiveRoom(provider(principal), branchId, roomId);
    // }
}
