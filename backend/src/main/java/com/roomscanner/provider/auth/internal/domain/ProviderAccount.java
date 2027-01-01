package com.roomscanner.provider.auth.internal.domain;

import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "provider_account")
public class ProviderAccount {
    @Id
    private UUID id;

    @Column(nullable = false, unique = true)
    private String email;

    @Column(nullable = false, unique = true)
    private String phone;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "country_of_residence", nullable = false, length = 2)
    private String countryOfResidence;

    @Column(name = "company_name", nullable = false)
    private String companyName;

    @Column(nullable = false)
    private String address;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @Column(nullable = false)
    private String status;

    @Column(name = "activation_token_hash", unique = true)
    private String activationTokenHash;

    @Column(name = "activation_expires_at")
    private Instant activationExpiresAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public ProviderAccount() {}

    public UUID getId() { return id; }
    public String getEmail() { return email; }
    public String getPhone() { return phone; }
    public String getCountryOfResidence() { return countryOfResidence; }
    public String getCompanyName() { return companyName; }
    public String getAddress() { return address; }
    public String getPasswordHash() { return passwordHash; }
    public String getStatus() { return status; }
    public String getActivationTokenHash() { return activationTokenHash; }
    public Instant getActivationExpiresAt() { return activationExpiresAt; }

    public void register(UUID accountId, String normalizedEmail, String e164Phone,
            String residenceCountry, String normalizedCompany, String companyAddress,
            String hashedPassword, String tokenHash, Instant expiresAt) {
        id = accountId;
        email = normalizedEmail;
        phone = e164Phone;
        countryOfResidence = residenceCountry;
        companyName = normalizedCompany;
        address = companyAddress;
        passwordHash = hashedPassword;
        status = "PENDING_ACTIVATION";
        activationTokenHash = tokenHash;
        activationExpiresAt = expiresAt;
    }

    public void replaceActivationToken(String tokenHash, Instant expiresAt) {
        activationTokenHash = tokenHash;
        activationExpiresAt = expiresAt;
    }

    public void activate() {
        status = "ACTIVE";
        activationTokenHash = null;
        activationExpiresAt = null;
    }
}
