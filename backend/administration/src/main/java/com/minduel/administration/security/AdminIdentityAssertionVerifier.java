package com.minduel.administration.security;

/** Adapter boundary for local assertions now and phishing-resistant passkey/MFA verification later. */
public interface AdminIdentityAssertionVerifier {
    VerifiedAssertion verify(String issuer, String subject, String assertion);

    record VerifiedAssertion(String issuer, String subject, Assurance assurance) {
        public VerifiedAssertion {
            if (issuer == null || issuer.isBlank() || subject == null || subject.isBlank() || assurance == null) {
                throw new IllegalArgumentException("verified admin assertion is incomplete");
            }
        }
    }

    enum Assurance {
        LOCAL_DETERMINISTIC,
        PHISHING_RESISTANT
    }
}
