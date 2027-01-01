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
import java.util.function.Consumer;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.mail.MailException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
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
import com.roomscanner.provider.auth.LoginRequest;
import com.roomscanner.provider.auth.LoginResponse;
import com.roomscanner.provider.platform.InvalidFieldException;

@Service
class DefaultAuthService implements AuthApi {
    private static final Duration ACTIVATION_LIFETIME = Duration.ofHours(24);
    private static final Duration RESEND_WAIT = Duration.ofSeconds(60);
    private static final int MAX_FAILURES = 5;
    private static final Duration FAILURE_WINDOW = Duration.ofSeconds(60);
    private static final Duration LOCKOUT_LENGTH = Duration.ofMinutes(15);
    private static final Set<String> ISO_COUNTRIES = Set.of(Locale.getISOCountries());
    private static final SecureRandom RANDOM = new SecureRandom();

    private final TransactionTemplate transactions;
    private final ProviderAccountRepository accounts;
    private final ActivationEmailSender emailSender;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;
    private final StringRedisTemplate loginRedis;
    private final AuthTokenService tokenService;
    private final PhoneNumberUtil phoneNumbers = PhoneNumberUtil.getInstance();

    DefaultAuthService(ProviderAccountRepository accounts, ActivationEmailSender emailSender,
            PasswordEncoder passwordEncoder, Clock authClock,
            @Qualifier("loginRedisTemplate") StringRedisTemplate loginRedis,
            AuthTokenService tokenService, @Qualifier("transactionManager") PlatformTransactionManager manager) {
        this.transactions = new TransactionTemplate(manager);
        this.accounts = accounts;
        this.emailSender = emailSender;
        this.passwordEncoder = passwordEncoder;
        this.clock = authClock;
        this.loginRedis = loginRedis;
        this.tokenService = tokenService;
    }

    @Override
    public void register(RegisterAccountRequest request) {
        String email = request.email().strip().toLowerCase(Locale.ROOT);
        String token = newActivationToken();
        transactions.executeWithoutResult(status -> register(request, email, token));
        sendOrUndo(email, token, accounts::delete);
    }

    private void register(RegisterAccountRequest request, String email, String token) {
        String phone = normalizePhone(request.phone());
        var matches = accounts.findByEmailOrPhoneOrderById(email, phone);
        for (var old : matches) {
            if (old.getEmail().equals(email)
                    && (!isPending(old) || old.getActivationExpiresAt().isAfter(Instant.now(clock)))) throw emailTaken();
            if (!isPending(old)) throw phoneTaken();
            remove(old);
        }

        String country = request.countryOfResidence().strip().toUpperCase(Locale.ROOT);
        if (!ISO_COUNTRIES.contains(country)) {
            throw new InvalidFieldException("countryOfResidence", "Choose a valid country of residence.");
        }
        if (!request.password().equals(request.repeatPassword())) {
            throw new InvalidFieldException("repeatPassword", "Passwords don't match. Type the same password again.");
        }

        Instant now = Instant.now(clock);
        var account = new ProviderAccount();
        account.register(UUID.randomUUID(), email, phone, country, request.companyName().strip(),
                request.address().strip(), passwordEncoder.encode(request.password()),
                hashToken(token), now.plus(ACTIVATION_LIFETIME));
        try {
            accounts.saveAndFlush(account);
        } catch (DataIntegrityViolationException sameMoment) {
            // Someone else registered this email or phone between our check and our save.
            throw sameMoment.getCause() instanceof ConstraintViolationException unique
                    && "provider_account_phone_key".equals(unique.getConstraintName()) ? phoneTaken() : emailTaken();
        }
    }

    @Override
    @Transactional
    public void activate(ActivationRequest request) {
        String tokenHash = hashToken(request.token());
        ProviderAccount account = accounts.findByActivationTokenHash(tokenHash)
                .orElseThrow(ActivationLinkException::new);
        Instant expiry = account.getActivationExpiresAt();
        if (!isPending(account)
                || expiry == null || !expiry.isAfter(Instant.now(clock))) {
            throw new ActivationLinkException();
        }
        account.activate();
        accounts.saveAndFlush(account);
    }

    @Override
    public void resendActivation(ActivationResendRequest request) {
        String token = newActivationToken();
        PreviousLink old = transactions.execute(status -> replaceActivationToken(request, token));
        if (old == null) return;
        sendOrUndo(old.email(), token, account -> account.replaceActivationToken(old.tokenHash(), old.expiresAt()));
    }

    private record PreviousLink(String email, String tokenHash, Instant expiresAt) {}

    /** If the email fails, undo what we just saved, so the hotel can simply try again. */
    private void sendOrUndo(String email, String token, Consumer<ProviderAccount> undo) {
        try {
            emailSender.send(email, token);
        } catch (MailException failed) {
            // Finds nothing if the account was activated or got a newer link meanwhile, so that is never undone.
            transactions.executeWithoutResult(status ->
                    accounts.findByActivationTokenHash(hashToken(token)).ifPresent(undo));
            throw failed;
        }
    }

    private PreviousLink replaceActivationToken(ActivationResendRequest request, String token) {
        boolean hasEmail = request.email() != null && !request.email().isBlank();
        boolean hasToken = request.activationToken() != null && !request.activationToken().isBlank();
        if (hasEmail == hasToken) {
            throw new InvalidFieldException("email", "Provide the registered email address or the activation link.");
        }

        ProviderAccount account;
        if (hasEmail) {
            String email = request.email().strip().toLowerCase(Locale.ROOT);
            account = accounts.findLockedByEmail(email).orElse(null);
        } else {
            account = accounts.findByActivationTokenHash(hashToken(request.activationToken())).orElse(null);
            if (account == null || !isPending(account)) {
                throw new ActivationLinkException();
            }
        }
        if (account == null || !isPending(account)) {
            return null;
        }

        Instant now = Instant.now(clock);
        // The last link is less than a minute old and still works, so don't flood the mailbox.
        if (account.getActivationExpiresAt().isAfter(now.plus(ACTIVATION_LIFETIME).minus(RESEND_WAIT))) return null;

        var old = new PreviousLink(account.getEmail(), account.getActivationTokenHash(), account.getActivationExpiresAt());
        account.replaceActivationToken(hashToken(token), now.plus(ACTIVATION_LIFETIME));
        accounts.saveAndFlush(account);
        return old;
    }

    /** Not transactional: checking a password and asking Redis must not hold a database connection. */
    @Override
    public LoginResponse login(LoginRequest request) {
        String identifier = request.identifier().strip();
        ProviderAccount account;
        if (identifier.contains("@")) {
            account = accounts.findByEmail(identifier.toLowerCase(Locale.ROOT)).orElse(null);
        } else {
            try {
                account = accounts.findByPhone(normalizePhone(identifier)).orElse(null);
            } catch (InvalidFieldException exception) {
                account = null;
            }
        }

        if (account == null) {
            throw LoginException.wrongDetails();
        }

        refuseIfLocked(account);
        if (!passwordEncoder.matches(request.password(), account.getPasswordHash())) {
            countWrongPassword(account);
            throw LoginException.wrongDetails();
        }
        // Again, because other tries may have locked the account while we checked this password.
        refuseIfLocked(account);
        // Only after the right password, so a wrong one always gets the same message.
        if (!"ACTIVE".equals(account.getStatus())) {
            throw LoginException.notActivated();
        }

        loginRedis.delete(failuresKey(account));
        return new LoginResponse(tokenService.issue(account.getId()), AuthTokenService.ACCESS_TOKEN_SECONDS);
    }

    private static boolean isPending(ProviderAccount account) {
        return "PENDING_ACTIVATION".equals(account.getStatus());
    }

    private void remove(ProviderAccount old) {
        accounts.delete(old);
        accounts.flush(); // before the new account is saved with the same email or phone
    }

    private static InvalidFieldException emailTaken() {
        return new InvalidFieldException("email", "This email is already registered. Log in or use another email.");
    }

    private static InvalidFieldException phoneTaken() {
        return new InvalidFieldException("phone", "This phone number is already registered.");
    }

    private void refuseIfLocked(ProviderAccount account) {
        if (loginRedis.hasKey(lockoutKey(account))) {
            throw LoginException.locked();
        }
    }

    /** The fifth wrong password within 60 seconds locks the account. */
    private void countWrongPassword(ProviderAccount account) {
        String key = failuresKey(account);
        long now = Instant.now(clock).toEpochMilli();
        ZSetOperations<String, String> failures = loginRedis.opsForZSet();
        failures.removeRangeByScore(key, 0, now - FAILURE_WINDOW.toMillis());
        failures.add(key, UUID.randomUUID().toString(), now);
        loginRedis.expire(key, FAILURE_WINDOW);
        if (failures.size(key) >= MAX_FAILURES) {
            loginRedis.opsForValue().set(lockoutKey(account), "1", LOCKOUT_LENGTH);
            loginRedis.delete(key);
            throw LoginException.locked();
        }
    }

    private static String failuresKey(ProviderAccount account) { return "login-fail:" + account.getId(); }

    private static String lockoutKey(ProviderAccount account) { return "lockout:" + account.getId(); }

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
