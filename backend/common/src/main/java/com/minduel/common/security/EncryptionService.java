package com.minduel.common.security;

import com.minduel.common.security.DataKeyProvider.DataKey;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Envelope encryption for restricted fields: a managed KMS data key wraps AES-256-GCM payloads with
 * authenticated associated data (encryption context) and an explicit key version (SEC / PRIV).
 *
 * <p>Wire format (single line):
 *
 * <pre>
 * v1$aes-256-gcm$&lt;keyVersion&gt;$&lt;b64(edk)&gt;$&lt;b64(iv||ciphertext||tag)&gt;
 * </pre>
 */
public final class EncryptionService {
    public static final String ENVELOPE_VERSION = "v1";
    public static final String ALGORITHM = "aes-256-gcm";
    public static final int IV_LENGTH_BYTES = 12;
    public static final int TAG_LENGTH_BITS = 128;

    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final Base64.Encoder B64 = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder B64D = Base64.getUrlDecoder();

    private final DataKeyProvider dataKeyProvider;
    private final SecureRandom secureRandom;

    public EncryptionService(DataKeyProvider dataKeyProvider) {
        this(dataKeyProvider, new SecureRandom());
    }

    public EncryptionService(DataKeyProvider dataKeyProvider, SecureRandom secureRandom) {
        this.dataKeyProvider = Objects.requireNonNull(dataKeyProvider, "dataKeyProvider");
        this.secureRandom = Objects.requireNonNull(secureRandom, "secureRandom");
    }

    /**
     * Encrypts plaintext under a fresh data key. {@code context} is bound as GCM AAD and must be
     * supplied identically on decrypt (field name, account id, purpose, …).
     */
    public String encrypt(byte[] plaintext, Map<String, String> context) {
        Objects.requireNonNull(plaintext, "plaintext");
        String contextCanonical = canonicalContext(context);
        DataKey dataKey = dataKeyProvider.generateDataKey(contextCanonical);
        try {
            byte[] iv = new byte[IV_LENGTH_BYTES];
            secureRandom.nextBytes(iv);
            byte[] cipherAndTag = aesGcm(Cipher.ENCRYPT_MODE, dataKey.plaintextKey(), iv, plaintext, contextCanonical);
            byte[] packed = ByteBuffer.allocate(iv.length + cipherAndTag.length)
                    .put(iv)
                    .put(cipherAndTag)
                    .array();
            return String.join(
                    "$",
                    ENVELOPE_VERSION,
                    ALGORITHM,
                    dataKey.keyVersion(),
                    B64.encodeToString(dataKey.encryptedDataKey()),
                    B64.encodeToString(packed));
        } finally {
            zero(dataKey.plaintextKey());
        }
    }

    public String encryptUtf8(String plaintext, Map<String, String> context) {
        Objects.requireNonNull(plaintext, "plaintext");
        return encrypt(plaintext.getBytes(StandardCharsets.UTF_8), context);
    }

    public byte[] decrypt(String envelope, Map<String, String> context) {
        Objects.requireNonNull(envelope, "envelope");
        ParsedEnvelope parsed = parseEnvelope(envelope);
        String contextCanonical = canonicalContext(context);
        byte[] plaintextKey =
                dataKeyProvider.decryptDataKey(parsed.keyVersion(), parsed.encryptedDataKey(), contextCanonical);
        try {
            if (parsed.packed().length < IV_LENGTH_BYTES + 16) {
                throw new EncryptionException("ciphertext too short");
            }
            byte[] iv = Arrays.copyOfRange(parsed.packed(), 0, IV_LENGTH_BYTES);
            byte[] cipherAndTag = Arrays.copyOfRange(parsed.packed(), IV_LENGTH_BYTES, parsed.packed().length);
            return aesGcm(Cipher.DECRYPT_MODE, plaintextKey, iv, cipherAndTag, contextCanonical);
        } catch (EncryptionException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            throw new EncryptionException("decryption failed", ex);
        } finally {
            zero(plaintextKey);
        }
    }

    public String decryptUtf8(String envelope, Map<String, String> context) {
        return new String(decrypt(envelope, context), StandardCharsets.UTF_8);
    }

    /**
     * Re-encrypts under the current KMS key version (rotation). Fails if context does not match the
     * original envelope binding.
     */
    public String reencrypt(String envelope, Map<String, String> context) {
        byte[] plaintext = decrypt(envelope, context);
        try {
            return encrypt(plaintext, context);
        } finally {
            zero(plaintext);
        }
    }

    public boolean needsRotation(String envelope) {
        ParsedEnvelope parsed = parseEnvelope(envelope);
        return !dataKeyProvider.currentKeyVersion().equals(parsed.keyVersion());
    }

    public ParsedEnvelope parseEnvelope(String envelope) {
        Objects.requireNonNull(envelope, "envelope");
        String[] parts = envelope.split("\\$", 5);
        if (parts.length != 5) {
            throw new EncryptionException("invalid envelope format");
        }
        if (!ENVELOPE_VERSION.equals(parts[0]) || !ALGORITHM.equals(parts[1])) {
            throw new EncryptionException("unsupported envelope version or algorithm");
        }
        try {
            return new ParsedEnvelope(parts[0], parts[1], parts[2], B64D.decode(parts[3]), B64D.decode(parts[4]));
        } catch (IllegalArgumentException ex) {
            throw new EncryptionException("invalid envelope encoding", ex);
        }
    }

    static String canonicalContext(Map<String, String> context) {
        Objects.requireNonNull(context, "context");
        if (context.isEmpty()) {
            throw new IllegalArgumentException("encryption context must not be empty");
        }
        Map<String, String> ordered = new LinkedHashMap<>();
        context.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(e -> {
            if (e.getKey() == null || e.getKey().isBlank() || e.getValue() == null) {
                throw new IllegalArgumentException("context entries must be non-null");
            }
            ordered.put(e.getKey().trim(), e.getValue().trim());
        });
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> e : ordered.entrySet()) {
            if (sb.length() > 0) {
                sb.append('&');
            }
            sb.append(e.getKey()).append('=').append(e.getValue());
        }
        return sb.toString();
    }

    private static byte[] aesGcm(int mode, byte[] keyBytes, byte[] iv, byte[] input, String aad) {
        try {
            SecretKey key = new SecretKeySpec(keyBytes, "AES");
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(mode, key, new GCMParameterSpec(TAG_LENGTH_BITS, iv));
            cipher.updateAAD(aad.getBytes(StandardCharsets.UTF_8));
            return cipher.doFinal(input);
        } catch (GeneralSecurityException ex) {
            throw new EncryptionException("AES-GCM operation failed", ex);
        }
    }

    private static void zero(byte[] bytes) {
        if (bytes != null) {
            Arrays.fill(bytes, (byte) 0);
        }
    }

    public record ParsedEnvelope(
            String version, String algorithm, String keyVersion, byte[] encryptedDataKey, byte[] packed) {
        public ParsedEnvelope {
            Objects.requireNonNull(version, "version");
            Objects.requireNonNull(algorithm, "algorithm");
            Objects.requireNonNull(keyVersion, "keyVersion");
            encryptedDataKey = encryptedDataKey.clone();
            packed = packed.clone();
        }

        @Override
        public byte[] encryptedDataKey() {
            return encryptedDataKey.clone();
        }

        @Override
        public byte[] packed() {
            return packed.clone();
        }
    }

    public static final class EncryptionException extends RuntimeException {
        public EncryptionException(String message) {
            super(message);
        }

        public EncryptionException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
