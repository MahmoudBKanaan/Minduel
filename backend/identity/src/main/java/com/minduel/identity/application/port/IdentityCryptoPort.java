package com.minduel.identity.application.port;

/** Hashing/encryption helpers for identity (lookup hashes, token digests, email ciphertext). */
public interface IdentityCryptoPort {
    byte[] emailLookupHash(String canonicalEmail);

    byte[] encryptEmail(String canonicalEmail);

    /** Recover private identity data only for an authenticated subject export. */
    default String decryptEmail(byte[] ciphertext) {
        throw new UnsupportedOperationException("Private identity export is not supported by this adapter");
    }

    byte[] hashToken(String rawToken);

    String generateOpaqueToken();
}
