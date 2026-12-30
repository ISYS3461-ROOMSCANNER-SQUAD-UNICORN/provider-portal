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

import com.roomscanner.provider.property.internal.dto.BranchInternalSummary;
import com.roomscanner.provider.property.internal.dto.CreateBranchRequest;
import com.roomscanner.provider.property.internal.dto.UpdateBranchRequest;
import com.roomscanner.provider.property.internal.serviceInterface.PropertyInternalApi;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/properties/branches")
class BranchController {

    private final PropertyInternalApi internalProperty;

    BranchController(PropertyInternalApi internalProperty) {
        this.internalProperty = internalProperty;
    }

    private static UUID provider(Principal principal) {
        try {
            return UUID.fromString(principal.getName());
        } catch (IllegalArgumentException invalid) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Provider identity required");
        }
    }

    /**
     * Branches of the logged-in provider. The id comes from the login, not from the
     * request.
     */
    @GetMapping
    List<BranchInternalSummary> myBranches(Principal principal) {
        return internalProperty.branchesForProvider(provider(principal));
    }

    @GetMapping("/{branchId}")
    BranchInternalSummary myBranch(Principal principal, @PathVariable UUID branchId) {
        return internalProperty.branchByIdForProvider(provider(principal), branchId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Branch not found."));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.NO_CONTENT) // 204: no json for client to parse (see request in frontend /shared/api/client.js)
    void createBranch(
        Principal principal,
        @Valid @RequestBody CreateBranchRequest request
    ) {
        internalProperty.createBranch(provider(principal), request);
    }

    @PutMapping("/{branchId}")
    @ResponseStatus(HttpStatus.NO_CONTENT) // 204: no json for client to parse (see request in frontend /shared/api/client.js)
    void updateBranch(
        Principal principal,
        @PathVariable UUID branchId,
        @Valid @RequestBody UpdateBranchRequest request
    ) {
        internalProperty.updateBranch(provider(principal), branchId, request);
    }
}