package com.roomscanner.provider.property.internal.controller;

import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.roomscanner.provider.property.CountrySummary;
import com.roomscanner.provider.property.PropertyApi;

@RestController
@RequestMapping("/api/v1/reference/countries")
class CountryController {
    private final PropertyApi property;

    CountryController(PropertyApi property) { this.property = property; }

    @GetMapping
    List<CountrySummary> countries() { return property.countries(); }
}
