package com.minduel.common.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Objects;
import javax.crypto.Mac;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Approved hashing for Minduel: keyed HMAC for lookup/pseudonymous hashes and Argon2id for
 * passwords/secrets. Every digest is version-prefixed for rotation (SEC / privacy minimisation).
 *
 * <p>Formats:
 *
 * <ul>
 *   <li>Lookup: {@code v1$hmac-sha256$<hex>}
 *   <li>Password: {@code v1$argon2id$<spring-argon2-encoded>}
 * </ul>
 */
public final class HashingService {
    public static final String LOOKUP_VERSION = "v1";
    public static final String LOOKUP_ALGORITHM = "hmac-sha256";
    public static final String PASSWORD_VERSION = "v1";
    public static final String PASSWORD_ALGORITHM = "argon2id";

    private static final String LOOKUP_PREFIX = LOOKUP_VERSION + "$" + LOOKUP_ALGORITHM + "$";
    private static final String PASSWORD_PREFIX = PASSWORD_VERSION + "$" + PASSWORD_ALGORITHM + "$";
    private static final String HMAC_ALG = "HmacSHA256";

    private final SecretKey lookupKey;
    private final PasswordEncoder passwordEncoder;
    private final SecureRandom secureRandom;

    public HashingService(byte[] lookupHmacKey) {
        this(lookupHmacKey, defaultArgon2Encoder(), new SecureRandom());
    }

    public HashingService(byte[] lookupHmacKey, PasswordEncoder passwordEncoder, SecureRandom secureRandom) {
        Objects.requireNonNull(lookupHmacKey, "lookupHmacKey");
        if (lookupHmacKey.length < 32) {
            throw new IllegalArgumentException("lookup HMAC key must be at least 32 bytes");
        }
        this.lookupKey = new SecretKeySpec(lookupHmacKey.clone(), HMAC_ALG);
        this.passwordEncoder = Objects.requireNonNull(passwordEncoder, "passwordEncoder");
        this.secureRandom = Objects.requireNonNull(secureRandom, "secureRandom");
    }

    /** Spring Security Argon2id defaults (memory/time/parallelism suitable for interactive auth). */
    public static PasswordEncoder defaultArgon2Encoder() {
        // saltLength=16, hashLength=32, parallelism=1, memory=16MiB, iterations=3
        return Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8();
    }

    /**
     * Computes a versioned keyed HMAC lookup hash for a canonical UTF-8 value (email, push token id,
     * etc.). Output is suitable for equality lookups, not for password storage.
     */
    public String lookupHash(String canonicalValue) {
        Objects.requireNonNull(canonicalValue, "canonicalValue");
        byte[] mac = hmacSha256(canonicalValue.getBytes(StandardCharsets.UTF_8));
        return LOOKUP_PREFIX + HexFormat.of().formatHex(mac);
    }

    public String lookupHash(byte[] canonicalBytes) {
        Objects.requireNonNull(canonicalBytes, "canonicalBytes");
        return LOOKUP_PREFIX + HexFormat.of().formatHex(hmacSha256(canonicalBytes));
    }

    /** Constant-time comparison of two versioned lookup hashes. */
    public boolean lookupHashMatches(String versionedHash, String canonicalValue) {
        Objects.requireNonNull(versionedHash, "versionedHash");
        String expected = lookupHash(canonicalValue);
        return constantTimeEquals(expected, versionedHash);
    }

    /**
     * Constant-time equality for versioned hash strings (or any secret-bearing ASCII/UTF-8 tokens).
     * Length mismatch still walks a fixed path to reduce trivial timing leaks.
     */
    public static boolean constantTimeEquals(String left, String right) {
        if (left == null || right == null) {
            return left == right;
        }
        byte[] a = left.getBytes(StandardCharsets.UTF_8);
        byte[] b = right.getBytes(StandardCharsets.UTF_8);
        // MessageDigest.isEqual is constant-time for equal lengths; pad compare when lengths differ.
        int len = Math.max(a.length, b.length);
        int result = a.length ^ b.length;
        for (int i = 0; i < len; i++) {
            byte x = i < a.length ? a[i] : 0;
            byte y = i < b.length ? b[i] : 0;
            result |= (x ^ y);
        }
        return result == 0;
    }

    /** Hashes a password/secret with Argon2id and a version prefix. */
    public String hashPassword(char[] password) {
        Objects.requireNonNull(password, "password");
        if (password.length == 0) {
            throw new IllegalArgumentException("password must not be empty");
        }
        String encoded = passwordEncoder.encode(new String(password));
        // Clear temporary String is imperfect; callers should zero the char[] when possible.
        return PASSWORD_PREFIX + encoded;
    }

    public String hashPassword(String password) {
        Objects.requireNonNull(password, "password");
        return hashPassword(password.toCharArray());
    }

    /** Verifies a password against a versioned Argon2id hash. */
    public boolean verifyPassword(String versionedHash, char[] password) {
        Objects.requireNonNull(versionedHash, "versionedHash");
        Objects.requireNonNull(password, "password");
        ParsedHash parsed = parse(versionedHash);
        if (!PASSWORD_VERSION.equals(parsed.version())
                || !PASSWORD_ALGORITHM.equals(parsed.algorithm())) {
            return false;
        }
        return passwordEncoder.matches(new String(password), parsed.payload());
    }

    public boolean verifyPassword(String versionedHash, String password) {
        return verifyPassword(versionedHash, password.toCharArray());
    }

    /**
     * Returns true when a password hash should be re-encoded with the current algorithm/version
     * (version migration after verify succeeds).
     */
    public boolean needsPasswordRehash(String versionedHash) {
        Objects.requireNonNull(versionedHash, "versionedHash");
        try {
            ParsedHash parsed = parse(versionedHash);
            return !PASSWORD_VERSION.equals(parsed.version())
                    || !PASSWORD_ALGORITHM.equals(parsed.algorithm());
        } catch (RuntimeException ex) {
            return true;
        }
    }

    /**
     * Migrates a verified password to the current versioned Argon2id encoding. Call only after
     * {@link #verifyPassword} succeeds.
     */
    public String migratePasswordHash(String currentVersionedHash, char[] password) {
        if (!verifyPassword(currentVersionedHash, password)) {
            throw new IllegalArgumentException("password does not match current hash");
        }
        if (!needsPasswordRehash(currentVersionedHash)) {
            return currentVersionedHash;
        }
        return hashPassword(password);
    }

    public String migratePasswordHash(String currentVersionedHash, String password) {
        return migratePasswordHash(currentVersionedHash, password.toCharArray());
    }

    public boolean isLookupHash(String value) {
        return value != null && value.startsWith(LOOKUP_PREFIX);
    }

    public boolean isPasswordHash(String value) {
        return value != null && value.startsWith(PASSWORD_PREFIX);
    }

    public ParsedHash parse(String versionedHash) {
        Objects.requireNonNull(versionedHash, "versionedHash");
        String[] parts = versionedHash.split("\\$", 3);
        if (parts.length != 3 || parts[0].isBlank() || parts[1].isBlank() || parts[2].isBlank()) {
            throw new IllegalArgumentException("hash must be version$algorithm$payload");
        }
        return new ParsedHash(
                parts[0].toLowerCase(Locale.ROOT), parts[1].toLowerCase(Locale.ROOT), parts[2]);
    }

    /** Generates a cryptographically strong key suitable for {@link #lookupHash}. */
    public byte[] newLookupKey() {
        byte[] key = new byte[32];
        secureRandom.nextBytes(key);
        return key;
    }

    private byte[] hmacSha256(byte[] message) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALG);
            mac.init(lookupKey);
            return mac.doFinal(message);
        } catch (Exception ex) {
            throw new IllegalStateException("HMAC-SHA256 unavailable", ex);
        }
    }

    public record ParsedHash(String version, String algorithm, String payload) {
        public ParsedHash {
            Objects.requireNonNull(version, "version");
            Objects.requireNonNull(algorithm, "algorithm");
            Objects.requireNonNull(payload, "payload");
        }
    }
}
