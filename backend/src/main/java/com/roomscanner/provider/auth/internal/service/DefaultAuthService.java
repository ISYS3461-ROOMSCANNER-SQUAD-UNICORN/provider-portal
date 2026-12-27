package com.roomscanner.provider.auth.internal.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.Base64;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.google.i18n.phonenumbers.NumberParseException;
import com.google.i18n.phonenumbers.PhoneNumberUtil;
import com.google.i18n.phonenumbers.Phonenumber.PhoneNumber;
import com.roomscanner.provider.auth.ActivationRequest;
import com.roomscanner.provider.auth.ActivationResendRequest;
import com.roomscanner.provider.auth.AuthApi;
import com.roomscanner.provider.auth.RegisterAccountRequest;
import com.roomscanner.provider.auth.internal.domain.ProviderAccount;
import com.roomscanner.provider.auth.internal.repository.ProviderAccountRepository;

@Service
@Transactional
class DefaultAuthService implements AuthApi {
    private static final Duration ACTIVATION_LIFETIME = Duration.ofHours(24);
    private static final Set<String> ISO_COUNTRIES = Set.of(Locale.getISOCountries());
    private static final SecureRandom RANDOM = new SecureRandom();

    private final ProviderAccountRepository accounts;
    private final ActivationEmailSender emailSender;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;
    private final PhoneNumberUtil phoneNumbers = PhoneNumberUtil.getInstance();

    DefaultAuthService(ProviderAccountRepository accounts, ActivationEmailSender emailSender,
            PasswordEncoder passwordEncoder, Clock authClock) {
        this.accounts = accounts;
        this.emailSender = emailSender;
        this.passwordEncoder = passwordEncoder;
        this.clock = authClock;
    }

    @Override
    public void register(RegisterAccountRequest request) {
        String email = request.email().strip().toLowerCase(Locale.ROOT);
        if (accounts.existsByEmail(email)) {
            throw new InvalidFieldException("email", "This email is already registered. Log in or use another email.");
        }

        String phone = normalizePhone(request.phone());
        if (accounts.existsByPhone(phone)) {
            throw new InvalidFieldException("phone", "This phone number is already registered.");
        }

        String country = request.countryOfResidence().strip().toUpperCase(Locale.ROOT);
        if (!ISO_COUNTRIES.contains(country)) {
            throw new InvalidFieldException("countryOfResidence", "Choose a valid country of residence.");
        }
        if (!request.password().equals(request.repeatPassword())) {
            throw new InvalidFieldException("repeatPassword", "Passwords don't match. Type the same password again.");
        }

        String token = newActivationToken();
        Instant now = Instant.now(clock);
        var account = new ProviderAccount();
        account.register(UUID.randomUUID(), email, phone, country, request.companyName().strip(),
                request.address().strip(), passwordEncoder.encode(request.password()),
                hashToken(token), now.plus(ACTIVATION_LIFETIME));
        accounts.saveAndFlush(account);
        emailSender.send(email, token);
    }

    @Override
    public void activate(ActivationRequest request) {
        String tokenHash = hashToken(request.token());
        ProviderAccount account = accounts.findByActivationTokenHash(tokenHash)
                .orElseThrow(ActivationLinkException::new);
        Instant expiry = account.getActivationExpiresAt();
        if (!"PENDING_ACTIVATION".equals(account.getStatus())
                || expiry == null || !expiry.isAfter(Instant.now(clock))) {
            throw new ActivationLinkException();
        }
        account.activate();
        accounts.saveAndFlush(account);
    }

    @Override
    public void resendActivation(ActivationResendRequest request) {
        boolean hasEmail = request.email() != null && !request.email().isBlank();
        boolean hasToken = request.activationToken() != null && !request.activationToken().isBlank();
        if (hasEmail == hasToken) {
            throw new InvalidFieldException("email", "Provide the registered email address or the activation link.");
        }

        ProviderAccount account;
        if (hasEmail) {
            String email = request.email().strip().toLowerCase(Locale.ROOT);
            account = accounts.findByEmail(email).orElse(null);
        } else {
            account = accounts.findByActivationTokenHash(hashToken(request.activationToken())).orElse(null);
            if (account == null || !"PENDING_ACTIVATION".equals(account.getStatus())) {
                throw new ActivationLinkException();
            }
        }
        if (account == null || !"PENDING_ACTIVATION".equals(account.getStatus())) {
            return;
        }

        String token = newActivationToken();
        account.replaceActivationToken(hashToken(token), Instant.now(clock).plus(ACTIVATION_LIFETIME));
        accounts.saveAndFlush(account);
        emailSender.send(account.getEmail(), token);
    }

    private String normalizePhone(String value) {
        try {
            PhoneNumber parsed = phoneNumbers.parse(value, "ZZ");
            int nationalDigits = phoneNumbers.getNationalSignificantNumber(parsed).length();
            if (!phoneNumbers.isValidNumber(parsed) || nationalDigits > 12) {
                throw new InvalidFieldException("phone", "Enter a valid phone number with up to 12 digits after the country code.");
            }
            return phoneNumbers.format(parsed, PhoneNumberUtil.PhoneNumberFormat.E164);
        } catch (NumberParseException exception) {
            throw new InvalidFieldException("phone", "Enter a valid phone number with up to 12 digits after the country code.");
        }
    }

    private static String newActivationToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String hashToken(String token) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available.", exception);
        }
    }
}
