package com.minduel.identity.infrastructure.provider;

import com.minduel.identity.application.ProviderLoginCommand;
import com.minduel.identity.application.port.ProviderAssertionPort.VerifiedProviderSubject;

/** Isolated verifier boundary implemented independently for each identity provider. */
public interface ProviderAssertionVerifier {
    ProviderLoginCommand.Provider provider();

    VerifiedProviderSubject verify(String assertion, String expectedNonce);
}
