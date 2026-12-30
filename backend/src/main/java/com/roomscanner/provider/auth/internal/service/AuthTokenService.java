package com.roomscanner.provider.auth.internal.service;

import java.text.ParseException;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.UUID;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import com.nimbusds.jose.EncryptionMethod;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWEAlgorithm;
import com.nimbusds.jose.JWEHeader;
import com.nimbusds.jose.crypto.DirectDecrypter;
import com.nimbusds.jose.crypto.DirectEncrypter;
import com.nimbusds.jwt.EncryptedJWT;
import com.nimbusds.jwt.JWTClaimsSet;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.stereotype.Service;

/** Makes the 15-minute login token, and checks it when the browser sends it back. */
@Service
class AuthTokenService implements JwtDecoder {
    static final int ACCESS_TOKEN_SECONDS = 15 * 60;
    private static final int KEY_BYTES = 32;

    private final SecretKey key;
    private final Clock clock;

    AuthTokenService(@Value("${app.auth.jwe-key}") String keyText, Clock clock) {
        // Anyone who knows this key can log in as any hotel, so the app doesn't start without a proper one.
        byte[] bytes = Base64.getDecoder().decode(keyText);
        if (bytes.length != KEY_BYTES) {
            throw new IllegalArgumentException("Set AUTH_JWE_KEY to 32 random bytes in base64: openssl rand -base64 32");
        }
        this.key = new SecretKeySpec(bytes, "AES");
        this.clock = clock;
    }

    String issue(UUID accountId) {
        Instant now = Instant.now(clock);
        var token = new EncryptedJWT(new JWEHeader(JWEAlgorithm.DIR, EncryptionMethod.A256GCM),
                new JWTClaimsSet.Builder()
                        .subject(accountId.toString())
                        .claim("role", "PROVIDER")
                        .jwtID(UUID.randomUUID().toString())
                        .issueTime(Date.from(now))
                        .expirationTime(Date.from(now.plusSeconds(ACCESS_TOKEN_SECONDS)))
                        .build());
        try {
            token.encrypt(new DirectEncrypter(key));
        } catch (JOSEException exception) {
            throw new IllegalStateException("Could not create login token.", exception);
        }
        return token.serialize();
    }

    /** Spring Security calls this for every request that carries a login token. */
    @Override
    public Jwt decode(String text) {
        try {
            var token = EncryptedJWT.parse(text);
            JWEHeader header = token.getHeader();
            if (!JWEAlgorithm.DIR.equals(header.getAlgorithm()) || !EncryptionMethod.A256GCM.equals(header.getEncryptionMethod())) {
                throw new BadJwtException("Not one of our tokens");
            }
            token.decrypt(new DirectDecrypter(key));
            JWTClaimsSet claims = token.getJWTClaimsSet();
            Instant expires = claims.getExpirationTime().toInstant();
            if (!expires.isAfter(Instant.now(clock))) throw new BadJwtException("Login token has expired");
            return Jwt.withTokenValue(text)
                    .header("alg", JWEAlgorithm.DIR.getName())
                    .subject(claims.getSubject())
                    .jti(claims.getJWTID())
                    .issuedAt(claims.getIssueTime().toInstant())
                    .expiresAt(expires)
                    .build();
        } catch (ParseException | JOSEException | RuntimeException invalid) {
            // RuntimeException too: the library throws several kinds when someone sends a broken token.
            throw new BadJwtException("Not a valid login token", invalid);
        }
    }
}
