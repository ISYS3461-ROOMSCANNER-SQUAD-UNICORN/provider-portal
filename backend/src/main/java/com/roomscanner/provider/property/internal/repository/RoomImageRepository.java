package com.roomscanner.provider.property.internal.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.roomscanner.provider.property.internal.domain.RoomImage;

public interface RoomImageRepository extends JpaRepository<RoomImage, UUID> {

    List<RoomImage> findByRoomIdOrderBySortOrderAsc(UUID roomId);
}