package com.roomscanner.provider.property.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "amenity")
public class Amenity {

    @Id
    @Column(name = "code", nullable = false)
    private String code;

    @Column(name = "label", nullable = false)
    private String label;

    protected Amenity() {
    }

    public Amenity(String code, String label) {
        this.code = code;
        this.label = label;
    }

    // Getters
    public String getCode() { return code; }
    public String getLabel() { return label; }

    // Setters
    public void setLabel(String label) { this.label = label; }
}