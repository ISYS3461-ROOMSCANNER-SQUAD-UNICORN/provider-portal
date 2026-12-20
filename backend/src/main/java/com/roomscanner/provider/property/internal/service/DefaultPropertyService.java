package com.roomscanner.provider.property.internal.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.roomscanner.provider.property.CitySummary;
import com.roomscanner.provider.property.CountrySummary;
import com.roomscanner.provider.property.PropertyApi;
import com.roomscanner.provider.property.internal.repository.CityRepository;
import com.roomscanner.provider.property.internal.repository.CountryRepository;

@Service
@Transactional(readOnly = true)
class DefaultPropertyService implements PropertyApi {

    private final CountryRepository countries;
    private final CityRepository cities;

    DefaultPropertyService(
        CountryRepository countries,
        CityRepository cities
    ) {
        this.countries = countries;
        this.cities = cities;
    }

    @Override
    public List<CountrySummary> countries() {
        return countries.findAllByOrderByNameAsc()
            .stream()
            .map(country -> new CountrySummary(
                country.getCode(),
                country.getName()
            )).toList();
    }

    @Override
    public List<CitySummary> cities(String countryCode) {
        return cities.findByCountryCode(countryCode)
            .stream()
            .map(city -> new CitySummary(
                city.getId(),
                city.getCountryCode(),
                city.getName(),
                city.getTimeZone()
            )).toList();
    }
}