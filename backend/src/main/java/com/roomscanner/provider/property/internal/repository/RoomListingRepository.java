package com.roomscanner.provider.property.internal.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import com.roomscanner.provider.property.internal.domain.RoomListing;

public interface RoomListingRepository extends JpaRepository<RoomListing, UUID> {

    List<RoomListing> findByBranchIdOrderByNameAsc(UUID branchId);

    // The branchId check is the ownership check: a room from another branch simply isn't found.
    Optional<RoomListing> findByIdAndBranchId(UUID id, UUID branchId);

    /**
     * Rebuilds the words CP can search for, for every room in the branch. Call it in the same transaction as any
     * change to a room, its amenities, its branch name, its hotel type or the company name.
     */
    @Modifying(flushAutomatically = true) // save the change first, so the words are built from it
    @Query(nativeQuery = true, value = """
        UPDATE room_listing r
        SET search_text = to_tsvector('simple', concat_ws(' ',
            r.name,
            r.description,
            CASE r.bed_type
                WHEN 'BUNK_BED' THEN 'bunk bed'
                WHEN 'SINGLE_TWIN_BED' THEN 'single twin bed'
                WHEN 'DOUBLE_BED' THEN 'double bed'
            END,
            CASE r.provider_category
                WHEN 'RESORT' THEN 'resort'
                WHEN 'HOTEL' THEN 'hotel'
                WHEN 'MOTEL_HOSTEL' THEN 'motel hostel'
                WHEN 'HOMESTAY' THEN 'homestay'
            END,
            (SELECT string_agg(a.label, ' ') FROM room_amenity ra
                JOIN amenity a ON a.code = ra.amenity_code WHERE ra.room_id = r.id),
            b.name,
            (SELECT p.company_name FROM provider_account p WHERE p.id = b.provider_id)))
        FROM branch b
        WHERE b.id = r.branch_id AND b.id = :branchId
        """)
    void rebuildSearchText(UUID branchId);
}
