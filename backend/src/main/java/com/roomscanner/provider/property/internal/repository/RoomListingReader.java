package com.roomscanner.provider.property.internal.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import com.roomscanner.provider.property.BranchCity;
import com.roomscanner.provider.property.RoomListingSummary;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Reads bookable room listings. Rooms that cannot be booked are treated as if they do not exist. */
@Repository
public class RoomListingReader {
    private static final String BOOKABLE_ROOMS = """
            SELECT r.id, b.provider_id, b.address, c.name AS city, c.country_code,
                   r.name, COALESCE(r.description, '') AS description, r.bed_type,
                   r.quantity, r.price_per_night,
                   ARRAY(SELECT i.file_path FROM room_image i WHERE i.room_id = r.id
                         ORDER BY i.sort_order, i.id) AS images,
                   ARRAY(SELECT a.amenity_code FROM room_amenity a WHERE a.room_id = r.id
                         ORDER BY a.amenity_code) AS amenities
            FROM room_listing r
            JOIN branch b ON b.id = r.branch_id
            JOIN city c ON c.id = b.city_id
            WHERE r.provider_bookable
            """;

    private final JdbcClient jdbc;
    private final String imagesUrl;

    RoomListingReader(@Qualifier("mainJdbcTemplate") JdbcTemplate main,
            @Value("${app.storage.public-url:}") String imagesUrl) {
        this.jdbc = JdbcClient.create(main);
        this.imagesUrl = imagesUrl.replaceAll("/+$", "");
    }

    public boolean branchExists(UUID branchId) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM branch WHERE id = :id)")
                .param("id", branchId).query(Boolean.class).single();
    }

    public Optional<BranchCity> branchCity(UUID branchId) {
        return jdbc.sql("SELECT c.country_code, c.name FROM branch b JOIN city c ON c.id = b.city_id WHERE b.id = :id")
                .param("id", branchId)
                .query((row, number) -> new BranchCity(row.getString("country_code"), row.getString("name"))).optional();
    }

    public List<RoomListingSummary> inBranch(UUID branchId, int offset, int limit) {
        return jdbc.sql(BOOKABLE_ROOMS + " AND r.branch_id = :branch ORDER BY r.id LIMIT :limit OFFSET :offset")
                .param("branch", branchId).param("limit", limit).param("offset", offset)
                .query((row, number) -> toSummary(row)).list();
    }

    public Optional<RoomListingSummary> find(UUID roomId) {
        return jdbc.sql(BOOKABLE_ROOMS + " AND r.id = :id")
                .param("id", roomId).query((row, number) -> toSummary(row)).optional();
    }

    private RoomListingSummary toSummary(ResultSet row) throws SQLException {
        return new RoomListingSummary(
                row.getObject("id", UUID.class), row.getObject("provider_id", UUID.class),
                row.getString("address"), row.getString("city"), row.getString("country_code"),
                row.getString("name"), row.getString("description"), row.getString("bed_type"),
                row.getInt("quantity"), row.getInt("price_per_night"),
                imageUrls(texts(row, "images")), List.of(texts(row, "amenities")));
    }

    /** The database keeps only the file's key (A09). Without a public address there is no link to give. */
    private List<String> imageUrls(String[] keys) {
        if (imagesUrl.isBlank()) return List.of();
        return Stream.of(keys).map(key -> imagesUrl + "/" + key).toList();
    }

    private static String[] texts(ResultSet row, String column) throws SQLException {
        return (String[]) row.getArray(column).getArray();
    }
}
