package com.minduel.testsupport.fakes;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Fake Google identity / ID-token verifier for tests (ticket 2170).
 *
 * <p>Accepts only assertions that start with {@code fake-google:} under {@link FailureMode#NONE}.
 * Does not contact Google JWKS or any network.
 */
public final class FakeGoogleIdentityAdapter extends AbstractFakeAdapter {
    public static final String ISSUER = "https://accounts.google.com";
    public static final String ASSERTION_PREFIX = "fake-google:";

    public FakeGoogleIdentityAdapter() {
        super("fake-google-identity");
    }

    public VerifiedSubject verify(String idToken, String expectedNonce) {
        Objects.requireNonNull(idToken, "idToken");
        Objects.requireNonNull(expectedNonce, "expectedNonce");
        enforceSuccessPath("verify");
        if (!idToken.startsWith(ASSERTION_PREFIX)) {
            throw new FakeAdapterException(name(), FailureMode.UNAUTHORIZED, "not a fake Google assertion");
        }
        if (expectedNonce.isBlank()) {
            throw new FakeAdapterException(name(), FailureMode.INVALID_ARGUMENT, "nonce required");
        }
        String subject = idToken.substring(ASSERTION_PREFIX.length()).trim();
        if (subject.isEmpty()) {
            subject = "google-sub-"
                    + UUID.nameUUIDFromBytes(idToken.getBytes(StandardCharsets.UTF_8))
                            .toString();
        }
        return new VerifiedSubject(ISSUER, subject, Optional.empty(), true);
    }

    /** Build a deterministic accepted assertion for tests. */
    public static String assertionFor(String subject) {
        return ASSERTION_PREFIX + Objects.requireNonNull(subject, "subject").toLowerCase(Locale.ROOT);
    }

    public record VerifiedSubject(
            String issuer, String subject, Optional<byte[]> emailCiphertext, boolean emailVerified) {
        public VerifiedSubject {
            Objects.requireNonNull(issuer, "issuer");
            Objects.requireNonNull(subject, "subject");
            Objects.requireNonNull(emailCiphertext, "emailCiphertext");
        }
    }
}
