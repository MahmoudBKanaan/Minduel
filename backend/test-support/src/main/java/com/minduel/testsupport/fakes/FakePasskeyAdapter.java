package com.minduel.testsupport.fakes;

import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Fake WebAuthn/passkey verifier for tests (ticket 2170).
 *
 * <p>Credentials registered via {@link #register} succeed under {@link FailureMode#NONE}; unknown
 * credentials yield {@link FailureMode#UNAUTHORIZED}-style failures.
 */
public final class FakePasskeyAdapter extends AbstractFakeAdapter {
    public static final String ISSUER = "minduel-passkey-fake";

    private final Set<String> registeredCredentialIds = ConcurrentHashMap.newKeySet();

    public FakePasskeyAdapter() {
        super("fake-passkey");
    }

    public void register(String credentialId) {
        Objects.requireNonNull(credentialId, "credentialId");
        registeredCredentialIds.add(credentialId.toLowerCase(Locale.ROOT));
        record("register");
    }

    public VerifiedPasskey verify(String credentialId, String clientDataJson, String origin) {
        Objects.requireNonNull(credentialId, "credentialId");
        Objects.requireNonNull(clientDataJson, "clientDataJson");
        Objects.requireNonNull(origin, "origin");
        enforceSuccessPath("verify");
        String id = credentialId.toLowerCase(Locale.ROOT);
        if (!registeredCredentialIds.contains(id)) {
            throw new FakeAdapterException(name(), FailureMode.UNAUTHORIZED, "unknown credential");
        }
        if (origin.isBlank() || !clientDataJson.contains(origin)) {
            throw new FakeAdapterException(name(), FailureMode.UNAUTHORIZED, "origin mismatch");
        }
        return new VerifiedPasskey(ISSUER, "passkey:" + id, origin);
    }

    @Override
    protected void clearAdapterState() {
        registeredCredentialIds.clear();
    }

    public record VerifiedPasskey(String issuer, String subject, String origin) {
        public VerifiedPasskey {
            Objects.requireNonNull(issuer, "issuer");
            Objects.requireNonNull(subject, "subject");
            Objects.requireNonNull(origin, "origin");
        }
    }
}
