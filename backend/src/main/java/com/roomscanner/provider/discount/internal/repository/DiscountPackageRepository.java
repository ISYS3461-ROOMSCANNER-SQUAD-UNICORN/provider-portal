package com.roomscanner.provider.discount.internal.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.roomscanner.provider.discount.internal.domain.DiscountPackage;

public interface DiscountPackageRepository extends JpaRepository<DiscountPackage, UUID> {

    java.util.List<DiscountPackage> findByProviderIdAndStatusOrderByNameAsc(UUID providerId, String status);

    Optional<DiscountPackage> findByIdAndProviderIdAndStatus(UUID id, UUID providerId, String status);
}
