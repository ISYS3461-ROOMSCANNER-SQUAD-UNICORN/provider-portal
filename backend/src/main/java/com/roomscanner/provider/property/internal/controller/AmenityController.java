package com.roomscanner.provider.property.internal.controller;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.roomscanner.provider.property.AmenitySummary;
import com.roomscanner.provider.property.PropertyApi;


@RestController
@RequestMapping("/api/v1/properties/amenities")
class AmenityController {

    private final PropertyApi property;

    AmenityController(PropertyApi property) {
        this.property = property;
    }

    // The fixed amenity list, for the room form's chips/checkboxes
    @GetMapping
    List<AmenitySummary> amenities() {
        return property.amenities();
    }
}
