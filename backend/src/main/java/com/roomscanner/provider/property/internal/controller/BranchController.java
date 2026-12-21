package com.roomscanner.provider.property.internal.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.roomscanner.provider.property.internal.dto.BranchInternalSummary;
import com.roomscanner.provider.property.internal.serviceInterface.PropertyInternalApi;

@RestController
@RequestMapping("/api/v1/properties/branches")
class BranchController {

    private final PropertyInternalApi internalProperty;

    BranchController(PropertyInternalApi internalProperty) {
        this.internalProperty = internalProperty;
    }

    /** Branches of the logged-in provider. The id comes from the login, not from the request. */
    // TODO: replace (UUID providerId) with way to get logged in user later
    @GetMapping
    List<BranchInternalSummary> myBranches(@RequestParam UUID providerId) {
        return internalProperty.branchesForProvider(providerId);
    }

    @GetMapping("/{branchId}")
    BranchInternalSummary myBranch(@PathVariable UUID branchId, @RequestParam UUID providerId) {
        return internalProperty.branchById(branchId)
            .orElseThrow(() -> new ResponseStatusException(
                HttpStatus.NOT_FOUND, 
                "Branch not found"
            ));
    }
}