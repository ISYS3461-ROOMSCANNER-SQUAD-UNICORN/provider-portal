package com.roomscanner.provider.property.internal.service;

import com.roomscanner.provider.property.BookingInventory;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
class BookingInventoryService implements BookingInventory {
    private final JdbcTemplate main;

    BookingInventoryService(@Qualifier("mainJdbcTemplate") JdbcTemplate main) {
        this.main = main;
    }

    @Override
    public Optional<Room> find(UUID provider, UUID branch, UUID room, String country) {
        return main.query("""
                SELECT p.company_name, b.name, b.address, r.name, c.name, c.time_zone, r.quantity
                FROM room_listing r JOIN branch b ON b.id = r.branch_id
                JOIN city c ON c.id = b.city_id
                JOIN provider_account p ON p.id = b.provider_id
                WHERE p.id = ? AND b.id = ? AND r.id = ? AND c.country_code = ?
                """, (rs, row) -> new Room(rs.getString(1), rs.getString(2), rs.getString(3),
                rs.getString(4), rs.getString(5), rs.getString(6), rs.getInt(7)),
                provider, branch, room, country).stream().findFirst();
    }
}
