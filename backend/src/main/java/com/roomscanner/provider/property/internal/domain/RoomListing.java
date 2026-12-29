
package com.roomscanner.provider.property.internal.domain;

import java.time.OffsetDateTime;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.Table;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "room_listing")
public class RoomListing {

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

    // PostgreSQL-specific TSVECTOR column. Not written by JPA: the database default (''::tsvector) fills it.
    @Column(name = "search_text", insertable = false, updatable = false, columnDefinition = "tsvector")
    private String searchText;

    @Column(name = "provider_category")
    private String providerCategory;

    @Column(name = "provider_bookable", nullable = false)
    private Boolean providerBookable;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @ManyToMany
    @JoinTable(
        name = "room_amenity",
        joinColumns = @JoinColumn(name = "room_id"),
        inverseJoinColumns = @JoinColumn(name = "amenity_code")
    )
    private Set<Amenity> amenities = new HashSet<>();

    // Default constructor for JPA
    protected RoomListing() {
    }

    // Constructor for creating a new room listing
    public RoomListing(
            UUID branchId,
            String name,
            String bedType,
            Integer quantity,
            Integer capacity,
            Integer pricePerNight,
            String currency,
            String description,
            String providerCategory,
            Boolean providerBookable
    ) {
        this.branchId = branchId;
        this.name = name;
        this.bedType = bedType;
        this.quantity = quantity;
        this.capacity = capacity;
        this.pricePerNight = pricePerNight;
        this.currency = currency;
        this.description = description;
        this.providerCategory = providerCategory;
        this.providerBookable = providerBookable;
    }

    // Getters
    public UUID getId() {
        return id;
    }

    public UUID getBranchId() {
        return branchId;
    }

    public String getName() {
        return name;
    }

    public String getBedType() {
        return bedType;
    }

    public Integer getQuantity() {
        return quantity;
    }

    public Integer getCapacity() {
        return capacity;
    }

    public Integer getPricePerNight() {
        return pricePerNight;
    }

    public String getCurrency() {
        return currency;
    }

    public String getDescription() {
        return description;
    }

    public String getSearchText() {
        return searchText;
    }

    public String getProviderCategory() {
        return providerCategory;
    }

    public Boolean getProviderBookable() {
        return providerBookable;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public OffsetDateTime getUpdatedAt() {
        return updatedAt;
    }

    public Set<Amenity> getAmenities() {
        return Collections.unmodifiableSet(amenities);
    }

    // Replaces the whole set in one call, for the edit form ("these are the amenities now")
    public void setAmenities(Set<Amenity> amenities) {
        this.amenities.clear();
        this.amenities.addAll(amenities);
    }

    // Setters
    public void setBranchId(UUID branchId) {
        this.branchId = branchId;
    }

    public void setName(String name) {
        this.name = name;
    }

    public void setBedType(String bedType) {
        this.bedType = bedType;
    }

    public void setQuantity(Integer quantity) {
        this.quantity = quantity;
    }

    public void setCapacity(Integer capacity) {
        this.capacity = capacity;
    }

    public void setPricePerNight(Integer pricePerNight) {
        this.pricePerNight = pricePerNight;
    }

    public void setCurrency(String currency) {
        this.currency = currency;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public void setProviderCategory(String providerCategory) {
        this.providerCategory = providerCategory;
    }

    public void setProviderBookable(Boolean providerBookable) {
        this.providerBookable = providerBookable;
    }

    public void addAmenity(Amenity amenity) { 
        amenities.add(amenity); 
    }
    public void removeAmenity(Amenity amenity) { 
        amenities.remove(amenity); 
    }
}
