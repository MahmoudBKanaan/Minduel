package com.minduel.testsupport.fakes;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Fake KMS for envelope encrypt/decrypt and MAC in tests (ticket 2170).
 *
 * <p>Uses in-process HMAC material only — never a cloud KMS. Ciphertext is reversible under the
 * same key alias so identity/crypto unit tests stay deterministic.
 */
public final class FakeKmsAdapter extends AbstractFakeAdapter {
    private final ConcurrentMap<String, byte[]> keys = new ConcurrentHashMap<>();

    public FakeKmsAdapter() {
        super("fake-kms");
        // Default test key — not a production secret.
        keys.put("test/default", "test-only-kms-key-material".getBytes(StandardCharsets.UTF_8));
    }

    public void putKey(String keyAlias, byte[] material) {
        Objects.requireNonNull(keyAlias, "keyAlias");
        Objects.requireNonNull(material, "material");
        keys.put(keyAlias, Arrays.copyOf(material, material.length));
        record("putKey");
    }

    public byte[] encrypt(String keyAlias, byte[] plaintext) {
        Objects.requireNonNull(keyAlias, "keyAlias");
        Objects.requireNonNull(plaintext, "plaintext");
        enforceSuccessPath("encrypt");
        byte[] key = requireKey(keyAlias);
        byte[] mac = hmac(key, plaintext);
        byte[] out = new byte[4 + plaintext.length + mac.length];
        out[0] = 'F';
        out[1] = 'K';
        out[2] = 'M';
        out[3] = 'S';
        System.arraycopy(plaintext, 0, out, 4, plaintext.length);
        System.arraycopy(mac, 0, out, 4 + plaintext.length, mac.length);
        return out;
    }

    public byte[] decrypt(String keyAlias, byte[] ciphertext) {
        Objects.requireNonNull(keyAlias, "keyAlias");
        Objects.requireNonNull(ciphertext, "ciphertext");
        enforceSuccessPath("decrypt");
        byte[] key = requireKey(keyAlias);
        if (ciphertext.length < 4 + 32 || ciphertext[0] != 'F' || ciphertext[1] != 'K') {
            throw new FakeAdapterException(name(), FailureMode.INVALID_ARGUMENT, "bad ciphertext");
        }
        int plainLen = ciphertext.length - 4 - 32;
        byte[] plaintext = Arrays.copyOfRange(ciphertext, 4, 4 + plainLen);
        byte[] expected = hmac(key, plaintext);
        byte[] actual = Arrays.copyOfRange(ciphertext, 4 + plainLen, ciphertext.length);
        if (!Arrays.equals(expected, actual)) {
            throw new FakeAdapterException(name(), FailureMode.UNAUTHORIZED, "mac mismatch");
        }
        return plaintext;
    }

    public String encryptToBase64(String keyAlias, String plaintext) {
        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(encrypt(keyAlias, plaintext.getBytes(StandardCharsets.UTF_8)));
    }

    private byte[] requireKey(String keyAlias) {
        byte[] key = keys.get(keyAlias);
        if (key == null) {
            throw new FakeAdapterException(name(), FailureMode.NOT_FOUND, "unknown key alias: " + keyAlias);
        }
        return key;
    }

    private static byte[] hmac(byte[] key, byte[] data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return mac.doFinal(data);
        } catch (Exception e) {
            throw new IllegalStateException("HMAC failed", e);
        }
    }

    @Override
    protected void clearAdapterState() {
        keys.clear();
        keys.put("test/default", "test-only-kms-key-material".getBytes(StandardCharsets.UTF_8));
    }
}
