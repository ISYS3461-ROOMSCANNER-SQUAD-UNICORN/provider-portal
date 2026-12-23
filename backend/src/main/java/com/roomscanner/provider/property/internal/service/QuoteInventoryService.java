package com.roomscanner.provider.property.internal.service;

import com.roomscanner.provider.property.QuoteInventory;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
class QuoteInventoryService implements QuoteInventory {
    private final JdbcTemplate main;

    QuoteInventoryService(@Qualifier("mainJdbcTemplate") JdbcTemplate main) {
        this.main = main;
    }

    @Override
    public Optional<Listing> find(UUID roomId) {
        return main.query("""
                SELECT b.provider_id, b.id, c.country_code, r.quantity, r.price_per_night
                FROM room_listing r JOIN branch b ON b.id = r.branch_id
                JOIN city c ON c.id = b.city_id
                WHERE r.id = ? AND r.provider_bookable AND r.price_per_night > 0
                """, (rs, row) -> new Listing(rs.getObject(1, UUID.class), rs.getObject(2, UUID.class),
                rs.getString(3), rs.getInt(4), rs.getInt(5)), roomId).stream().findFirst();
    }
}
