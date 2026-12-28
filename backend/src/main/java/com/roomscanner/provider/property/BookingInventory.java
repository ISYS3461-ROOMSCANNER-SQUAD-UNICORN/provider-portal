package com.roomscanner.provider.property;

import java.util.Optional;
import java.util.UUID;

public interface BookingInventory {
    Optional<Room> find(UUID provider, UUID branch, UUID room, String country);

    record Room(String providerName, String branchName, String branchAddress,
                String roomName, String city, String timeZone, int quantity) {}
}
