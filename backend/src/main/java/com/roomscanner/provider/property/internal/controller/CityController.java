package com.roomscanner.provider.property.internal.controller;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.roomscanner.provider.property.CitySummary;
import com.roomscanner.provider.property.PropertyApi;

@RestController
@RequestMapping("/api/v1/cities")
class CityController {

    private final PropertyApi property;

    CityController(PropertyApi property) {
        this.property = property;
    }

    @GetMapping
    List<CitySummary> cities(
        @RequestParam String countryCode
    ) {
        return property.cities(countryCode);
    }
}