package com.roomscanner.provider.discount.internal.domain;

import java.time.OffsetDateTime;
import java.util.UUID;

import org.hibernate.annotations.CreationTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

// room_id deliberately has no FK to room_listing: property owns rooms, discount only stores the id.
@Entity
@Table(name = "room_discount")
public class RoomDiscount {

    @Id
    @Column(name = "room_id", nullable = false, updatable = false)
    private UUID roomId;

    @Column(name = "package_id", nullable = false)
    private UUID packageId;

    @CreationTimestamp
    @Column(name = "assigned_at", nullable = false, updatable = false)
    private OffsetDateTime assignedAt;

    protected RoomDiscount() {
    }

    public RoomDiscount(UUID roomId, UUID packageId) {
        this.roomId = roomId;
        this.packageId = packageId;
    }

    // Getters
    public UUID getRoomId() { return roomId; }
    public UUID getPackageId() { return packageId; }
    public OffsetDateTime getAssignedAt() { return assignedAt; }
}
