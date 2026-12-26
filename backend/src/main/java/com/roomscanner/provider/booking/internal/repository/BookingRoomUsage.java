package com.roomscanner.provider.booking.internal.repository;

import com.roomscanner.provider.property.RoomsInUse;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Component
class BookingRoomUsage implements RoomsInUse {
    private final BookingShardRouter shards;

    BookingRoomUsage(BookingShardRouter shards) {
        this.shards = shards;
    }

    @Override
    public int freeRooms(String country, UUID room, LocalDate arrival, LocalDate departure, int quantity) {
        if (!arrival.isBefore(departure) || quantity < 0) throw new IllegalArgumentException("Invalid stay or quantity");
        return shards.forBranchCountry(country).read(db ->
                (int) Math.max(0, quantity - RoomOccupancy.peak(db, room, arrival, departure, null)));
    }

    @Override
    public void changeQuantity(String country, UUID room, ZoneId propertyZone, int remainingQuantity, Runnable commitChange) {
        if (remainingQuantity < 0) throw new IllegalArgumentException("Negative room quantity");
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("Start the Main transaction inside the room change callback");
        }
        shards.forBranchCountry(country).write(db -> {
            RoomOccupancy.lock(db, room);
            long occupied = RoomOccupancy.peak(db, room, LocalDate.now(propertyZone), null, null);
            if (occupied > remainingQuantity) throw new InUse(occupied);
            commitChange.run();
            return null;
        });
    }
}
