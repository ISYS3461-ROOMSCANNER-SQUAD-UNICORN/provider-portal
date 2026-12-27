package com.roomscanner.provider.platform.internal;

import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Objects;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

/** Checks that a pass was really signed by CP, for us, and has not expired (contract §3.3, D21). */
final class CpPassDecoder {
    private CpPassDecoder() {}

    static JwtDecoder create(String publicKey) {
        if (publicKey.isBlank()) {
            // The app may start without CP's key, but then nobody gets in.
            return token -> { throw new BadJwtException("CP_PUBLIC_KEY is not set"); };
        }
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withPublicKey(readKey(publicKey))
                .signatureAlgorithm(SignatureAlgorithm.RS256).build();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                new JwtTimestampValidator(Duration.ofSeconds(30)), // small clock difference between servers
                new JwtClaimValidator<>("exp", Objects::nonNull),
                new JwtIssuerValidator("CP_SERVICE"),
                new JwtClaimValidator<List<String>>("aud", aud -> aud != null && aud.contains("PP_SERVICE"))));
        return decoder;
    }

    /** Accepts a PEM public key, with or without its BEGIN/END lines, so it fits on one line in .env. */
    private static RSAPublicKey readKey(String pem) {
        String base64 = pem.replaceAll("-----(BEGIN|END) PUBLIC KEY-----", "").replaceAll("\\s", "");
        try {
            return (RSAPublicKey) KeyFactory.getInstance("RSA")
                    .generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(base64)));
        } catch (GeneralSecurityException | IllegalArgumentException badKey) {
            throw new IllegalArgumentException("CP_PUBLIC_KEY must be an RSA public key in PEM format", badKey);
        }
    }
}
