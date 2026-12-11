package com.roomscanner.provider.property.internal.service;

import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.roomscanner.provider.property.CountrySummary;
import com.roomscanner.provider.property.PropertyApi;
import com.roomscanner.provider.property.internal.repository.CountryRepository;

@Service
@Transactional(readOnly = true)
class DefaultPropertyService implements PropertyApi {
    private final CountryRepository countries;

    DefaultPropertyService(CountryRepository countries) { this.countries = countries; }

    @Override
    public List<CountrySummary> countries() {
        return countries.findAllByOrderByNameAsc().stream()
                .map(country -> new CountrySummary(country.getCode(), country.getName())).toList();
    }
}
