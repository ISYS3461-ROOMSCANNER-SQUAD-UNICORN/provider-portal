package com.roomscanner.provider.property.internal.repository;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.roomscanner.provider.property.internal.domain.ArchivedRoomListing;

public interface ArchivedRoomRepository extends JpaRepository<ArchivedRoomListing, UUID> {
}
