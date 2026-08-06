package com.minduel.common.security;

/**
 * Managed KMS (or local test double) that supplies data-encryption keys for envelope encryption.
 * Production implementations call cloud KMS; tests use an in-memory provider.
 */
public interface DataKeyProvider {

    /** Generates a new plaintext data key wrapped under the current KMS key version. */
    DataKey generateDataKey(String encryptionContext);

    /**
     * Unwraps a previously returned encrypted data key. {@code encryptionContext} must match the
     * context used at generate time.
     */
    byte[] decryptDataKey(String keyVersion, byte[] encryptedDataKey, String encryptionContext);

    /** Current primary key version used for new envelopes. */
    String currentKeyVersion();

    record DataKey(String keyVersion, byte[] plaintextKey, byte[] encryptedDataKey) {
        public DataKey {
            if (keyVersion == null || keyVersion.isBlank()) {
                throw new IllegalArgumentException("keyVersion required");
            }
            if (plaintextKey == null || plaintextKey.length != 32) {
                throw new IllegalArgumentException("plaintextKey must be 32 bytes (AES-256)");
            }
            if (encryptedDataKey == null || encryptedDataKey.length == 0) {
                throw new IllegalArgumentException("encryptedDataKey required");
            }
            plaintextKey = plaintextKey.clone();
            encryptedDataKey = encryptedDataKey.clone();
        }

        @Override
        public byte[] plaintextKey() {
            return plaintextKey.clone();
        }

        @Override
        public byte[] encryptedDataKey() {
            return encryptedDataKey.clone();
        }
    }
}
