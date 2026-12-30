package com.roomscanner.provider.discount.internal.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.roomscanner.provider.discount.DiscountApi;
import com.roomscanner.provider.discount.DiscountSummary;

@RestController
@RequestMapping("/api/v1/discounts")
class DiscountController {

    // TODO: delete later when get logged in providerId from auth
    // TODO: replace MOCK_PROVIDER_ID with that auth providerId
    // private static final UUID MOCK_PROVIDER_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");

    private final DiscountApi discountApi;

    DiscountController(DiscountApi discountApi) {
        this.discountApi = discountApi;
    }

    // "status" isn't used yet: this always returns active packages, which is all the form needs.
    // @GetMapping
    // List<DiscountSummary> discounts(@RequestParam(required = false) String status) {
    //     return discountApi.activePackagesForProvider(MOCK_PROVIDER_ID);
    // }
}
