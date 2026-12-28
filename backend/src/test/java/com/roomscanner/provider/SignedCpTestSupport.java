package com.roomscanner.provider;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

abstract class SignedCpTestSupport {
    static final KeyPair CP_KEYS = newKeys(); // the test plays CP
    @DynamicPropertySource
    static void givePpTheCpPublicKey(DynamicPropertyRegistry registry) {
        registry.add("app.cp.public-key", () -> "-----BEGIN PUBLIC KEY-----\n"
                + Base64.getMimeEncoder().encodeToString(CP_KEYS.getPublic().getEncoded())
                + "\n-----END PUBLIC KEY-----");
    }

    static String cpAuthorization() {
        try {
            return "Bearer " + sign(CP_KEYS, validPass().build());
        } catch (Exception error) {
            throw new AssertionError("Could not sign the test CP token", error);
        }
    }

    static JWTClaimsSet.Builder validPass() {
        return new JWTClaimsSet.Builder().issuer("CP_SERVICE").audience("PP_SERVICE")
                .claim("scope", "CP_SERVICE").expirationTime(Date.from(Instant.now().plusSeconds(60)));
    }

    static String sign(KeyPair keys, JWTClaimsSet claims) throws Exception {
        SignedJWT pass = new SignedJWT(new JWSHeader(JWSAlgorithm.RS256), claims);
        pass.sign(new RSASSASigner(keys.getPrivate()));
        return pass.serialize();
    }

    static KeyPair newKeys() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (java.security.NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
