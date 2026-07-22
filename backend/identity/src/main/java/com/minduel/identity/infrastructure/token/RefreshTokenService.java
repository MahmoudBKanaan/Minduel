package com.minduel.identity.infrastructure.token;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Objects;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Generates 256-bit cryptographically random opaque refresh tokens and derives keyed hashes for
 * durable storage. Raw tokens are never persisted (KB session security).
 */
public final class RefreshTokenService {
    public static final int TOKEN_BYTES = 32; // 256-bit
    public static final String HASH_VERSION = "v1";

    private final byte[] hmacKey;
    private final SecureRandom secureRandom;

    public RefreshTokenService(byte[] hmacKey) {
        this(hmacKey, new SecureRandom());
    }

    public RefreshTokenService(byte[] hmacKey, SecureRandom secureRandom) {
        Objects.requireNonNull(hmacKey, "hmacKey");
        if (hmacKey.length < 32) {
            throw new IllegalArgumentException("hmacKey must be at least 32 bytes");
        }
        this.hmacKey = hmacKey.clone();
        this.secureRandom = Objects.requireNonNull(secureRandom, "secureRandom");
    }

    /** Generates a new opaque refresh token (base64url, 256-bit entropy). */
    public GeneratedRefreshToken generate() {
        byte[] raw = new byte[TOKEN_BYTES];
        secureRandom.nextBytes(raw);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
        byte[] hash = hash(token);
        return new GeneratedRefreshToken(token, hash);
    }

    /**
     * Computes the keyed hash that must be stored and compared. Output is raw HMAC-SHA256 bytes
     * suitable for {@code session.refresh_token_hash}.
     */
    public byte[] hash(String opaqueToken) {
        Objects.requireNonNull(opaqueToken, "opaqueToken");
        if (opaqueToken.isBlank()) {
            throw new IllegalArgumentException("opaqueToken must not be blank");
        }
        return hmac(opaqueToken.getBytes(StandardCharsets.US_ASCII));
    }

    /** Versioned hex form for logs/diagnostics only — not a substitute for raw hash columns. */
    public String hashHexVersioned(String opaqueToken) {
        return HASH_VERSION + "$hmac-sha256$" + HexFormat.of().formatHex(hash(opaqueToken));
    }

    public boolean matches(String opaqueToken, byte[] storedHash) {
        Objects.requireNonNull(storedHash, "storedHash");
        return MessageDigest.isEqual(hash(opaqueToken), storedHash);
    }

    private byte[] hmac(byte[] message) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(hmacKey, "HmacSHA256"));
            return mac.doFinal(message);
        } catch (Exception ex) {
            throw new IllegalStateException("HMAC-SHA256 unavailable", ex);
        }
    }

    public record GeneratedRefreshToken(String token, byte[] hash) {
        public GeneratedRefreshToken {
            Objects.requireNonNull(token, "token");
            Objects.requireNonNull(hash, "hash");
            hash = hash.clone();
        }

        @Override
        public byte[] hash() {
            return hash.clone();
        }
    }
}
