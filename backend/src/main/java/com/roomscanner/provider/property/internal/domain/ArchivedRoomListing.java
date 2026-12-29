package com.roomscanner.provider.property.internal.domain;

import java.time.OffsetDateTime;
import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "archived_room_listing")
public class ArchivedRoomListing {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "branch_id", nullable = false)
    private UUID branchId;

    @Column(name = "name", nullable = false)
    private String name;

    @Column(name = "bed_type", nullable = false)
    private String bedType;

    @Column(name = "quantity", nullable = false)
    private Integer quantity;

    @Column(name = "capacity", nullable = false)
    private Integer capacity;

    @Column(name = "price_per_night", nullable = false)
    private Integer pricePerNight;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "currency", nullable = false, length = 3)
    private String currency;

    @Column(name = "description")
    private String description;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "amenities", nullable = false, columnDefinition = "jsonb")
    private JsonNode amenities;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "images", nullable = false, columnDefinition = "jsonb")
    private JsonNode images;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @CreationTimestamp
    @Column(name = "archived_at", nullable = false, updatable = false)
    private OffsetDateTime archivedAt;

    protected ArchivedRoomListing() {
    }

    public ArchivedRoomListing(
            UUID branchId,
            String name,
            String bedType,
            Integer quantity,
            Integer capacity,
            Integer pricePerNight,
            String currency,
            String description,
            JsonNode amenities,
            JsonNode images,
            OffsetDateTime createdAt
    ) {
        this.branchId = branchId;
        this.name = name;
        this.bedType = bedType;
        this.quantity = quantity;
        this.capacity = capacity;
        this.pricePerNight = pricePerNight;
        this.currency = currency;
        this.description = description;
        this.amenities = amenities;
        this.images = images;
        this.createdAt = createdAt;
    }

    // Getters
    public UUID getId() { return id; }
    public UUID getBranchId() { return branchId; }
    public String getName() { return name; }
    public String getBedType() { return bedType; }
    public Integer getQuantity() { return quantity; }
    public Integer getCapacity() { return capacity; }
    public Integer getPricePerNight() { return pricePerNight; }
    public String getCurrency() { return currency; }
    public String getDescription() { return description; }
    public JsonNode getAmenities() { return amenities; }
    public JsonNode getImages() { return images; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public OffsetDateTime getArchivedAt() { return archivedAt; }
}