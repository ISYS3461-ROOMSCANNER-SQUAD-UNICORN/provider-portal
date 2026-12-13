package com.roomscanner.provider.property.internal.repository;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import com.roomscanner.provider.property.internal.domain.Country;

public interface CountryRepository extends JpaRepository<Country, String> {
    List<Country> findAllByOrderByNameAsc();
}
