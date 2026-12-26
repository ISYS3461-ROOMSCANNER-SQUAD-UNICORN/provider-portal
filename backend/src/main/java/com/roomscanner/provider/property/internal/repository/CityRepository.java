package com.roomscanner.provider.property.internal.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import com.roomscanner.provider.property.internal.domain.City;

public interface CityRepository extends JpaRepository<City, UUID> {
    List<City> findByCountryCodeOrderByNameAsc(String countryCode);
}
