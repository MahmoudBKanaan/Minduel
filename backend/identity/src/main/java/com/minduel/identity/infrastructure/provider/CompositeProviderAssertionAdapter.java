package com.minduel.identity.infrastructure.provider;

import com.minduel.identity.application.ProviderLoginCommand;
import com.minduel.identity.application.port.ProviderAssertionPort;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Dispatches assertions to an isolated provider-specific verifier and fails closed if absent. */
public final class CompositeProviderAssertionAdapter implements ProviderAssertionPort {
    private final Map<ProviderLoginCommand.Provider, ProviderAssertionVerifier> verifiers;

    public CompositeProviderAssertionAdapter(List<ProviderAssertionVerifier> verifiers) {
        EnumMap<ProviderLoginCommand.Provider, ProviderAssertionVerifier> indexed =
                new EnumMap<>(ProviderLoginCommand.Provider.class);
        for (ProviderAssertionVerifier verifier : verifiers) {
            if (indexed.putIfAbsent(verifier.provider(), verifier) != null) {
                throw new IllegalArgumentException("duplicate verifier for " + verifier.provider());
            }
        }
        this.verifiers = Map.copyOf(indexed);
    }

    @Override
    public VerifiedProviderSubject verify(ProviderLoginCommand.Provider provider, String assertion, String nonce) {
        ProviderAssertionVerifier verifier = verifiers.get(provider);
        if (verifier == null) {
            throw new ProviderVerificationException("provider is not enabled");
        }
        return verifier.verify(assertion, nonce);
    }
}
