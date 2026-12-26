package com.roomscanner.provider.property.internal.repository;

import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import com.roomscanner.provider.property.BranchSearchRequest;
import com.roomscanner.provider.property.BranchSearchSummary;
import java.util.HashMap;
import java.util.Map;
import java.sql.ResultSet;
import java.sql.SQLException;

/** Finds bookable rooms and groups them into one row per branch. */
@Repository
public class BranchSearchRepository {
    private final JdbcClient jdbc;

    BranchSearchRepository(@Qualifier("mainJdbcTemplate") JdbcTemplate main) {
        this.jdbc = JdbcClient.create(main);
    }

    public List<BranchSearchSummary> search(BranchSearchRequest request) {
        Map<String, Object> params = new HashMap<>();
        String filters = filters(request, params);
        return jdbc.sql("""
                SELECT b.id, b.provider_id, b.name, b.address,
                       c.name AS city, c.country_code,
                       MIN(r.provider_category) AS category,
                       MIN(r.price_per_night) AS min_price,
                       SUM(r.quantity) AS rooms,
                       ARRAY_AGG(DISTINCT r.bed_type) AS bed_types,
                       ARRAY(SELECT DISTINCT a.amenity_code FROM room_amenity a
                             WHERE a.room_id = ANY(ARRAY_AGG(r.id))
                             ORDER BY a.amenity_code) AS amenities
                FROM room_listing r
                JOIN branch b ON b.id = r.branch_id
                JOIN city c ON c.id = b.city_id
                WHERE c.country_code = :country
                  AND lower(c.name) = lower(:city)
                  AND r.provider_bookable
                """ + filters + """
                GROUP BY b.id, c.id
                ORDER BY b.id
                LIMIT :limit OFFSET :offset
                """)
                .params(params)
                .param("country", request.country())
                .param("city", request.city())
                .param("limit", request.limit())
                .param("offset", request.offset())
                .query((row, number) -> new BranchSearchSummary(
                        row.getObject("provider_id", UUID.class),
                        row.getObject("id", UUID.class),
                        row.getString("name"), row.getString("address"),
                        row.getString("category"),
                        row.getString("city"), row.getString("country_code"),
                        row.getInt("min_price"), row.getInt("rooms"),
                        codes(row, "amenities"), codes(row, "bed_types")))
                .list();
    }
    /** OR inside one filter, AND between filters (contract §5.1, D10). */
    private String filters(BranchSearchRequest request, Map<String, Object> params) {
        StringBuilder sql = new StringBuilder();
        if (!request.providerTypes().isEmpty()) {
            sql.append(" AND r.provider_category IN (:providerTypes)");
            params.put("providerTypes", request.providerTypes());
        }
        if (!request.bedTypes().isEmpty()) {
            sql.append(" AND r.bed_type IN (:bedTypes)");
            params.put("bedTypes", request.bedTypes());
        }
        if (!request.services().isEmpty()) {
            sql.append(" AND EXISTS (SELECT 1 FROM room_amenity a"
                    + " WHERE a.room_id = r.id AND a.amenity_code IN (:services))");
            params.put("services", request.services());
        }
        if (request.keyword() != null && !request.keyword().isBlank()) {
            sql.append(" AND r.search_text @@ plainto_tsquery('simple', :keyword)");
            params.put("keyword", request.keyword());
        }
        return sql.append("\n").toString();
    }
    private static List<String> codes(ResultSet row, String column) throws SQLException {
        return List.of((String[]) row.getArray(column).getArray());
    }
}