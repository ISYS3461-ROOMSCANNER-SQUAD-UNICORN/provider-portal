package com.roomscanner.provider.property.internal.service;

import com.roomscanner.provider.property.BranchLocations;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;

@Service
class BranchLocationService implements BranchLocations {
    private final NamedParameterJdbcTemplate main;

    BranchLocationService(@Qualifier("mainJdbcTemplate") JdbcTemplate main) {
        this.main = new NamedParameterJdbcTemplate(main);
    }

    @Override
    public Map<UUID, Location> findAll(Set<UUID> branches) {
        if (branches.isEmpty()) return Map.of();
        Map<UUID, Location> result = new HashMap<>();
        main.query("""
                SELECT b.id, c.name, c.time_zone FROM branch b
                JOIN city c ON c.id = b.city_id WHERE b.id IN (:ids)
                """, Map.of("ids", branches), rs -> {
            result.put(rs.getObject("id", UUID.class), new Location(rs.getString("name"), rs.getString("time_zone")));
        });
        return result;
    }
}
