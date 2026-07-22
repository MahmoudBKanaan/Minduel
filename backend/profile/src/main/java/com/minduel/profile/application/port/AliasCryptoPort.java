package com.minduel.profile.application.port;

/** Encrypts alias material for restricted-retention history (no plaintext in alias_history). */
public interface AliasCryptoPort {
    byte[] encryptAlias(String displayAlias);

    byte[] lookupHash(String canonicalAlias);
}
