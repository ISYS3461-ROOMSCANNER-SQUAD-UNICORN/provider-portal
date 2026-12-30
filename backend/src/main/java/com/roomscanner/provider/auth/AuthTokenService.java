package com.roomscanner.provider.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import com.nimbusds.jose.EncryptionMethod;
import com.nimbusds.jose.JWEAlgorithm;
import com.nimbusds.jose.JWEHeader;
import com.nimbusds.jose.JWEObject;
import com.nimbusds.jose.Payload;
import com.nimbusds.jose.crypto.DirectDecrypter;
import com.nimbusds.jose.crypto.DirectEncrypter;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class AuthTokenService {
    public static final int ACCESS_TOKEN_SECONDS = 15 * 60;

    private final SecretKey key;
    private final Clock clock;

    public AuthTokenService(@Value("${app.auth.jwe-key:ROOMSCANNER-DEV-KEY-CHANGE-ME}") String keyText, Clock clock) {
        try {
            byte[] keyBytes = MessageDigest.getInstance("SHA-256")
                    .digest(keyText.getBytes(StandardCharsets.UTF_8));
            this.key = new SecretKeySpec(keyBytes, "AES");
        } catch (java.security.NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available.", exception);
        }
        this.clock = clock;
    }

    public String issue(UUID accountId) {
        try {
            Instant expires = Instant.now(clock).plusSeconds(ACCESS_TOKEN_SECONDS);
            JWTClaimsSet claims = new JWTClaimsSet.Builder()
                    .subject(accountId.toString())
                    .issuer("PP")
                    .audience("PROVIDER_PORTAL")
                    .jwtID(UUID.randomUUID().toString())
                    .claim("role", "PROVIDER")
                    .expirationTime(Date.from(expires))
                    .issueTime(Date.from(Instant.now(clock)))
                    .build();
            JWEObject jwe = new JWEObject(
                    new JWEHeader(JWEAlgorithm.DIR, EncryptionMethod.A256GCM),
                    new Payload(claims.toJSONObject()));
            jwe.encrypt(new DirectEncrypter(key));
            return jwe.serialize();
        } catch (Exception exception) {
            throw new IllegalStateException("Could not create login token.", exception);
        }
    }

    public JWTClaimsSet parse(String token) {
        try {
            JWEObject jwe = JWEObject.parse(token);
            jwe.decrypt(new DirectDecrypter(key));
            JWTClaimsSet claims = JWTClaimsSet.parse(jwe.getPayload().toJSONObject());
            Date expiry = claims.getExpirationTime();
            if (expiry == null || !expiry.toInstant().isAfter(Instant.now(clock))) {
                return null;
            }
            return claims;
        } catch (Exception exception) {
            return null;
        }
    }
}
