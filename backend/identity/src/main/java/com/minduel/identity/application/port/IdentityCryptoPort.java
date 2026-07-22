package com.minduel.identity.application.port;

/** Hashing/encryption helpers for identity (lookup hashes, token digests, email ciphertext). */
public interface IdentityCryptoPort {
    byte[] emailLookupHash(String canonicalEmail);

    byte[] encryptEmail(String canonicalEmail);

    byte[] hashToken(String rawToken);

    String generateOpaqueToken();
}
