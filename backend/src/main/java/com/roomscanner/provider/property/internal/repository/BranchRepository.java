
package com.roomscanner.provider.property.internal.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.roomscanner.provider.property.internal.domain.Branch;
import com.roomscanner.provider.property.internal.dto.BranchInternalSummary;

public interface BranchRepository extends JpaRepository<Branch, UUID> {

    // Get branches for PropertyPage (only for logged in provider)
    @Query("""
            select new com.roomscanner.provider.property.internal.dto.BranchInternalSummary(
                b.id,
                b.providerId,
                b.name,
                b.address,
                b.cityId,
                b.createdAt,
                ct.name,
                ct.countryCode,
                co.name,
                ct.timeZone
            )
            from Branch b
                join City ct on ct.id = b.cityId
                join Country co on co.code = ct.countryCode
            where b.providerId = :providerId
            order by b.name
            """)
    List<BranchInternalSummary> findBranchesByProviderId(
        @Param("providerId") UUID providerId
    );

    // Get branch by ID
    @Query("""
            select new com.roomscanner.provider.property.internal.dto.BranchInternalSummary(
                b.id,
                b.providerId,
                b.name,
                b.address,
                b.cityId,
                b.createdAt,
                ct.name,
                ct.countryCode,
                co.name,
                ct.timeZone,
                case
                    when exists (select 1 from RoomListing r where r.branchId = b.id)
                      or exists (select 1 from ArchivedRoomListing a where a.branchId = b.id)
                    then true
                    else false
                end
            )
            from Branch b
                join City ct on ct.id = b.cityId
                join Country co on co.code = ct.countryCode
            where b.id = :branchId
                and b.providerId = :providerId
            """)
    Optional<BranchInternalSummary> findBranchByIdAndProviderId(
        @Param("providerId") UUID providerId,
        @Param("branchId") UUID branchId
    );

    // Get branch by branch and provider ID
    Optional<Branch> findByIdAndProviderId(UUID id, UUID providerId);
}
