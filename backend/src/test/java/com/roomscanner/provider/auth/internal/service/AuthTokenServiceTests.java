package com.roomscanner.provider.auth.internal.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.BadJwtException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AuthTokenServiceTests {
    private static final String KEY = Base64.getEncoder().encodeToString("32-character-key-used-in-a-test!".getBytes());
    private static final Instant LOGIN = Instant.parse("2026-12-30T10:00:00Z");
    private static final UUID ACCOUNT = UUID.randomUUID();

    @Test
    void tokenNamesTheAccountForFifteenMinutes() {
        String token = tokens(KEY, LOGIN).issue(ACCOUNT);

        assertThat(tokens(KEY, LOGIN.plus(Duration.ofSeconds(899))).decode(token).getSubject())
                .isEqualTo(ACCOUNT.toString());
        assertThatThrownBy(() -> tokens(KEY, LOGIN.plus(Duration.ofMinutes(15))).decode(token))
                .isInstanceOf(BadJwtException.class);
    }

    @Test
    void tokenMadeWithAnotherKeyIsRefused() {
        String forged = tokens(Base64.getEncoder().encodeToString("another-32-character-key-no-one!".getBytes()), LOGIN).issue(ACCOUNT);

        assertThatThrownBy(() -> tokens(KEY, LOGIN).decode(forged)).isInstanceOf(BadJwtException.class);
    }

    @Test
    void appRefusesToStartWithoutAProperKey() {
        assertThatThrownBy(() -> tokens("", LOGIN)).hasMessageContaining("AUTH_JWE_KEY");
        assertThatThrownBy(() -> tokens("c2hvcnQ=", LOGIN)).hasMessageContaining("AUTH_JWE_KEY");
    }

    private static AuthTokenService tokens(String key, Instant now) {
        return new AuthTokenService(key, Clock.fixed(now, ZoneOffset.UTC));
    }
}
