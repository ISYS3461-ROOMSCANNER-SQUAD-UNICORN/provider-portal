package com.roomscanner.provider.auth.internal.repository;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import com.roomscanner.provider.auth.internal.domain.ProviderAccount;

public interface ProviderAccountRepository extends JpaRepository<ProviderAccount, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<ProviderAccount> findByEmailOrPhoneOrderById(String email, String phone);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<ProviderAccount> findLockedByEmail(String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<ProviderAccount> findByActivationTokenHash(String activationTokenHash);
    Optional<ProviderAccount> findByEmail(String email);
    Optional<ProviderAccount> findByPhone(String phone);
}
