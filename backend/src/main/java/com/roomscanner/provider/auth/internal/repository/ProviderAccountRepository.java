package com.roomscanner.provider.auth.internal.repository;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import com.roomscanner.provider.auth.internal.domain.ProviderAccount;

public interface ProviderAccountRepository extends JpaRepository<ProviderAccount, UUID> {
    boolean existsByEmail(String email);
    boolean existsByPhone(String phone);
    Optional<ProviderAccount> findByActivationTokenHash(String activationTokenHash);
    Optional<ProviderAccount> findByEmail(String email);
    Optional<ProviderAccount> findByPhone(String phone);
}
