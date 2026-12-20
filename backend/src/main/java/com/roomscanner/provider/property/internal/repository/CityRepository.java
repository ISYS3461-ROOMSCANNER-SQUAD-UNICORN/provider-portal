package com.roomscanner.provider.property.internal.repository;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import com.roomscanner.provider.property.internal.domain.City;

public interface CityRepository extends JpaRepository<City, String> {
    List<City> findByCountryCode(String countryCode);
}
