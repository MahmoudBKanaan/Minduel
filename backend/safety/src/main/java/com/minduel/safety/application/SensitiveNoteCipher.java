package com.minduel.safety.application;

/**
 * Encrypts optional report/appeal free-text so plaintext is never persisted (KB privacy).
 */
public interface SensitiveNoteCipher {
    byte[] encrypt(String plaintext);

    /** Local AES-GCM style stand-in for unit tests and non-KMS environments. */
    static SensitiveNoteCipher memoryXorStub(byte[] keyMaterial) {
        return plaintext -> {
            if (plaintext == null || plaintext.isBlank()) {
                return null;
            }
            byte[] plain = plaintext.getBytes(java.nio.charset.StandardCharsets.UTF_8);
            byte[] out = new byte[plain.length];
            for (int i = 0; i < plain.length; i++) {
                out[i] = (byte) (plain[i] ^ keyMaterial[i % keyMaterial.length]);
            }
            return out;
        };
    }
}
