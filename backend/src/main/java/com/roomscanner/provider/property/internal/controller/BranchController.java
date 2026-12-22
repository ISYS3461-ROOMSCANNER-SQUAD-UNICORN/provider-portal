package com.roomscanner.provider.property.internal.controller;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import com.roomscanner.provider.property.internal.dto.BranchInternalSummary;
import com.roomscanner.provider.property.internal.dto.CreateBranchRequest;
import com.roomscanner.provider.property.internal.dto.UpdateBranchRequest;
import com.roomscanner.provider.property.internal.serviceInterface.PropertyInternalApi;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/properties/branches")
class BranchController {

    private final PropertyInternalApi internalProperty;

    // TODO: delete later when get logged in providerId from auth
    // TODO: replace MOCK_PROVIDER_ID with that auth providerId
    public static final UUID MOCK_PROVIDER_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");

    BranchController(PropertyInternalApi internalProperty) {
        this.internalProperty = internalProperty;
    }

    /**
     * Branches of the logged-in provider. The id comes from the login, not from the
     * request.
     */
    @GetMapping
    List<BranchInternalSummary> myBranches() {
        return internalProperty.branchesForProvider(MOCK_PROVIDER_ID);
    }

    @GetMapping("/{branchId}")
    BranchInternalSummary myBranch(@PathVariable UUID branchId) {
        return internalProperty.branchById(branchId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Branch not found"));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.NO_CONTENT) // 204: no json for client to parse (see request in frontend /shared/api/client.js)
    void createBranch(
        @Valid @RequestBody CreateBranchRequest request
    ) {
        internalProperty.createBranch(MOCK_PROVIDER_ID, request);
    }

    @PutMapping("/{branchId}")
    @ResponseStatus(HttpStatus.NO_CONTENT) // 204: no json for client to parse (see request in frontend /shared/api/client.js)
    void updateBranch(
        @PathVariable UUID branchId,
        @Valid @RequestBody UpdateBranchRequest request
    ) {
        internalProperty.updateBranch(MOCK_PROVIDER_ID, branchId, request);
    }
}