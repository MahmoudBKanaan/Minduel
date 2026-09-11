package com.minduel.identity.infrastructure.crypto;

import com.minduel.identity.application.port.IdentityCryptoPort;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Objects;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** HMAC-SHA-256 lookups/token digests and randomized AES-256-GCM identity encryption. */
public final class AesGcmIdentityCrypto implements IdentityCryptoPort {
    private static final byte VERSION = 1;
    private static final int NONCE_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final int TOKEN_BYTES = 32;
    private final SecretKeySpec hmacKey;
    private final SecretKeySpec encryptionKey;
    private final SecureRandom random;

    public AesGcmIdentityCrypto(byte[] hmacKey, byte[] encryptionKey) {
        this(hmacKey, encryptionKey, new SecureRandom());
    }

    AesGcmIdentityCrypto(byte[] hmacKey, byte[] encryptionKey, SecureRandom random) {
        this.hmacKey = new SecretKeySpec(requireKey(hmacKey, "hmacKey"), "HmacSHA256");
        byte[] aesKey = requireKey(encryptionKey, "encryptionKey");
        if (aesKey.length != 32) {
            throw new IllegalArgumentException("encryptionKey must be exactly 32 bytes");
        }
        this.encryptionKey = new SecretKeySpec(aesKey, "AES");
        this.random = Objects.requireNonNull(random, "random");
    }

    @Override
    public byte[] emailLookupHash(String canonicalEmail) {
        return hmac("email-lookup\0" + requireText(canonicalEmail));
    }

    @Override
    public byte[] encryptEmail(String canonicalEmail) {
        byte[] nonce = new byte[NONCE_BYTES];
        random.nextBytes(nonce);
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, encryptionKey, new GCMParameterSpec(TAG_BITS, nonce));
            cipher.updateAAD("minduel:identity-email:v1".getBytes(StandardCharsets.US_ASCII));
            byte[] ciphertext = cipher.doFinal(requireText(canonicalEmail).getBytes(StandardCharsets.UTF_8));
            return ByteBuffer.allocate(1 + nonce.length + ciphertext.length)
                    .put(VERSION)
                    .put(nonce)
                    .put(ciphertext)
                    .array();
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("AES-256-GCM unavailable", exception);
        }
    }

    @Override
    public String decryptEmail(byte[] envelope) {
        if (envelope == null || envelope.length < 1 + NONCE_BYTES + TAG_BITS / 8 || envelope[0] != VERSION) {
            throw new IllegalArgumentException("Invalid encrypted identity envelope");
        }
        try {
            byte[] nonce = java.util.Arrays.copyOfRange(envelope, 1, 1 + NONCE_BYTES);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, encryptionKey, new GCMParameterSpec(TAG_BITS, nonce));
            cipher.updateAAD("minduel:identity-email:v1".getBytes(StandardCharsets.US_ASCII));
            return new String(
                    cipher.doFinal(envelope, 1 + NONCE_BYTES, envelope.length - 1 - NONCE_BYTES),
                    StandardCharsets.UTF_8);
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Encrypted identity authentication failed", exception);
        }
    }

    @Override
    public byte[] hashToken(String rawToken) {
        return hmac("token\0" + requireText(rawToken));
    }

    @Override
    public String generateOpaqueToken() {
        byte[] token = new byte[TOKEN_BYTES];
        random.nextBytes(token);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(token);
    }

    private byte[] hmac(String value) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(hmacKey);
            return mac.doFinal(value.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("HMAC-SHA-256 unavailable", exception);
        }
    }

    private static byte[] requireKey(byte[] key, String name) {
        Objects.requireNonNull(key, name);
        if (key.length < 32) {
            throw new IllegalArgumentException(name + " must contain at least 32 bytes");
        }
        return key.clone();
    }

    private static String requireText(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("value must not be blank");
        }
        return value;
    }
}
