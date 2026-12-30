package com.roomscanner.provider.property.internal.domain;

import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "room_image")
public class RoomImage {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "room_id", nullable = false)
    private UUID roomId;

    @Column(name = "file_path", nullable = false)
    private String filePath;

    @Column(name = "sort_order", nullable = false)
    private Integer sortOrder;

    protected RoomImage() {
    }

    public RoomImage(UUID roomId, String filePath, Integer sortOrder) {
        this.roomId = roomId;
        this.filePath = filePath;
        this.sortOrder = sortOrder;
    }

    // Getters
    public UUID getId() { return id; }
    public UUID getRoomId() { return roomId; }
    public String getFilePath() { return filePath; }
    public Integer getSortOrder() { return sortOrder; }

    // Setters
    public void setRoomId(UUID roomId) { this.roomId = roomId; }
    public void setFilePath(String filePath) { this.filePath = filePath; }
    public void setSortOrder(Integer sortOrder) { this.sortOrder = sortOrder; }
}