package com.minduel.common.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Test/local KMS double: wraps data keys with a process-local master key. Not for production.
 * Supports multiple key versions for rotation tests.
 */
public final class InMemoryDataKeyProvider implements DataKeyProvider {
    private final Map<String, byte[]> masterKeys = new ConcurrentHashMap<>();
    private volatile String currentVersion;
    private final SecureRandom random = new SecureRandom();

    public InMemoryDataKeyProvider(String initialVersion, byte[] masterKey) {
        Objects.requireNonNull(initialVersion, "initialVersion");
        Objects.requireNonNull(masterKey, "masterKey");
        if (masterKey.length != 32) {
            throw new IllegalArgumentException("masterKey must be 32 bytes");
        }
        masterKeys.put(initialVersion, masterKey.clone());
        this.currentVersion = initialVersion;
    }

    public void rotate(String newVersion, byte[] newMasterKey) {
        Objects.requireNonNull(newVersion, "newVersion");
        Objects.requireNonNull(newMasterKey, "newMasterKey");
        if (newMasterKey.length != 32) {
            throw new IllegalArgumentException("masterKey must be 32 bytes");
        }
        masterKeys.put(newVersion, newMasterKey.clone());
        this.currentVersion = newVersion;
    }

    @Override
    public String currentKeyVersion() {
        return currentVersion;
    }

    @Override
    public DataKey generateDataKey(String encryptionContext) {
        byte[] plaintext = new byte[32];
        random.nextBytes(plaintext);
        byte[] encrypted = wrap(currentVersion, plaintext, encryptionContext);
        return new DataKey(currentVersion, plaintext, encrypted);
    }

    @Override
    public byte[] decryptDataKey(String keyVersion, byte[] encryptedDataKey, String encryptionContext) {
        byte[] master = masterKeys.get(keyVersion);
        if (master == null) {
            throw new EncryptionService.EncryptionException("unknown key version: " + keyVersion);
        }
        return unwrap(master, encryptedDataKey, encryptionContext);
    }

    private byte[] wrap(String version, byte[] plaintextKey, String context) {
        try {
            byte[] iv = new byte[12];
            random.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(
                    Cipher.ENCRYPT_MODE,
                    new SecretKeySpec(masterKeys.get(version), "AES"),
                    new GCMParameterSpec(128, iv));
            cipher.updateAAD(aad(version, context));
            byte[] ct = cipher.doFinal(plaintextKey);
            byte[] out = new byte[iv.length + ct.length];
            System.arraycopy(iv, 0, out, 0, iv.length);
            System.arraycopy(ct, 0, out, iv.length, ct.length);
            return out;
        } catch (Exception ex) {
            throw new EncryptionService.EncryptionException("wrap failed", ex);
        }
    }

    private byte[] unwrap(byte[] master, byte[] encrypted, String context) {
        try {
            if (encrypted.length < 12 + 16) {
                throw new EncryptionService.EncryptionException("edk too short");
            }
            byte[] iv = Arrays.copyOfRange(encrypted, 0, 12);
            byte[] ct = Arrays.copyOfRange(encrypted, 12, encrypted.length);
            // Recover version from map by matching master identity is not needed; caller passes version.
            String version = masterKeys.entrySet().stream()
                    .filter(e -> MessageDigest.isEqual(e.getValue(), master))
                    .map(Map.Entry::getKey)
                    .findFirst()
                    .orElseThrow();
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            SecretKey key = new SecretKeySpec(master, "AES");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, iv));
            cipher.updateAAD(aad(version, context));
            return cipher.doFinal(ct);
        } catch (EncryptionService.EncryptionException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new EncryptionService.EncryptionException("unwrap failed", ex);
        }
    }

    private static byte[] aad(String version, String context) {
        return (version + "|" + context).getBytes(StandardCharsets.UTF_8);
    }
}
