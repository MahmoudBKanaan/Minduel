package com.minduel.identity.application.port;

import com.minduel.identity.application.ProviderLoginCommand;
import java.util.Optional;

/** Validates Google ID tokens or passkey assertions and returns a verified subject binding. */
public interface ProviderAssertionPort {
    VerifiedProviderSubject verify(ProviderLoginCommand.Provider provider, String assertion, String nonce);

    record VerifiedProviderSubject(
            String issuer,
            String subject,
            Optional<byte[]> emailCiphertext,
            boolean emailVerified) {}
}
