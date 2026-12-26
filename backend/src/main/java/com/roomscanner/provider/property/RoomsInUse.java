package com.roomscanner.provider.property;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;

/** Property supplies the listing's country and zone. Booking owns occupancy on that shard. */
public interface RoomsInUse {
    int freeRooms(String country, UUID room, LocalDate arrival, LocalDate departure, int quantity);

    /** Pass zero to archive. The callback must commit Property's Main transaction before returning.
     * Call outside an existing Main transaction; re-read ownership and current listing within the callback. */
    void changeQuantity(String country, UUID room, ZoneId propertyZone, int remainingQuantity, Runnable commitChange);

    class InUse extends RuntimeException {
        public InUse(long occupied) {
            super("Room listing has " + occupied + " units in use.");
        }
    }
}
