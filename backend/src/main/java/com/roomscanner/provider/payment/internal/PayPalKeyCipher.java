package com.roomscanner.provider.payment.internal;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.encrypt.AesBytesEncryptor;
import org.springframework.security.crypto.encrypt.AesBytesEncryptor.CipherAlgorithm;
import org.springframework.security.crypto.encrypt.BytesEncryptor;
import org.springframework.security.crypto.keygen.KeyGenerators;
import org.springframework.stereotype.Component;

/** Encrypts the PayPal keys hotels give us (AES-256-GCM). C5.1 saves with it, C5.2 reads with it. */
@Component
class PayPalKeyCipher {
    private final BytesEncryptor aes;

    PayPalKeyCipher(@Value("${app.payment.keys-secret:}") String secret) {
        // The app may start without the secret, but then it cannot save or use any hotel's keys.
        this.aes = secret.isBlank() ? null : new AesBytesEncryptor(
                new SecretKeySpec(readSecret(secret), "AES"), KeyGenerators.secureRandom(16), CipherAlgorithm.GCM);
    }

    byte[] encrypt(String key) {
        return aes().encrypt(key.getBytes(StandardCharsets.UTF_8));
    }

    String decrypt(byte[] saved) {
        return new String(aes().decrypt(saved), StandardCharsets.UTF_8);
    }

    private BytesEncryptor aes() {
        if (aes == null) throw new IllegalStateException("Set PAYPAL_KEYS_SECRET before using hotels' PayPal keys");
        return aes;
    }

    private static byte[] readSecret(String secret) {
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(secret.strip());
        } catch (IllegalArgumentException notBase64) {
            bytes = new byte[0]; // No cause: it could carry part of the secret into the log.
        }
        if (bytes.length != 32) throw new IllegalArgumentException("PAYPAL_KEYS_SECRET must be 32 bytes in base64");
        return bytes;
    }
}
