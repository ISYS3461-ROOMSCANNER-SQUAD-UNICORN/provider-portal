package com.roomscanner.provider.property.internal.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.roomscanner.provider.property.internal.domain.Amenity;

public interface AmenityRepository extends JpaRepository<Amenity, String> {

    List<Amenity> findAllByOrderByLabelAsc();
}
