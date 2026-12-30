package com.roomscanner.provider.platform.internal;

import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.RSAPublicKeySpec;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.roomscanner.provider.platform.CpPassSigner;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.stereotype.Component;

/** Signs the short-lived pass that proves to CP that a request comes from us (contract §3.3, D21). */
@Component
class PpPassSigner implements CpPassSigner {
    private static final Duration LIFETIME = Duration.ofMinutes(1);

    private final JwtEncoder encoder;

    PpPassSigner(@Value("${app.cp.pp-private-key:}") String privateKey) {
        // The app may start without a key, but then it cannot call CP.
        this.encoder = privateKey.isBlank() ? null : createEncoder(privateKey);
    }

    @Override
    public String sign() {
        if (encoder == null) throw new IllegalStateException("Set PP_PRIVATE_KEY before calling Customer Portal");
        Instant now = Instant.now();
        var claims = JwtClaimsSet.builder().issuer("PP_SERVICE").audience(List.of("CP_SERVICE"))
                .claim("scope", "PP_SERVICE").issuedAt(now).expiresAt(now.plus(LIFETIME)).build();
        var header = JwsHeader.with(SignatureAlgorithm.RS256).type("JWT").build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    /** Accepts a PKCS#8 PEM key, with or without its BEGIN/END lines, so it fits on one line in .env. */
    private static JwtEncoder createEncoder(String pem) {
        String base64 = pem.replaceAll("-----(BEGIN|END) PRIVATE KEY-----", "").replaceAll("\\s", "");
        try {
            var factory = KeyFactory.getInstance("RSA");
            var privateKey = (RSAPrivateCrtKey) factory
                    .generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(base64)));
            var publicKey = (RSAPublicKey) factory.generatePublic(
                    new RSAPublicKeySpec(privateKey.getModulus(), privateKey.getPublicExponent()));
            var key = new RSAKey.Builder(publicKey).privateKey(privateKey).build();
            return new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(key)));
        } catch (GeneralSecurityException | IllegalArgumentException badKey) {
            // No cause: it could carry part of the key into the log.
            throw new IllegalArgumentException("PP_PRIVATE_KEY must be an RSA private key in PKCS#8 PEM format");
        }
    }
}
