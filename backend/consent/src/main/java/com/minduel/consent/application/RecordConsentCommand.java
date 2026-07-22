package com.minduel.consent.application;

import java.util.Objects;

public record RecordConsentCommand(
        String consentType,
        String policyVersion,
        Decision decision,
        Language language,
        String evidenceContext,
        String idempotencyKey) {
    public RecordConsentCommand {
        if (consentType == null || !consentType.matches("^[A-Z][A-Z0-9_]{2,63}$")) {
            throw new IllegalArgumentException("consentType is invalid");
        }
        if (policyVersion == null || policyVersion.isBlank() || policyVersion.length() > 64) {
            throw new IllegalArgumentException("policyVersion is invalid");
        }
        Objects.requireNonNull(decision, "decision");
        Objects.requireNonNull(language, "language");
        if (evidenceContext == null
                || evidenceContext.isBlank()
                || evidenceContext.length() > 128
                || !evidenceContext.matches("^[A-Za-z0-9._:/~-]+$")) {
            throw new IllegalArgumentException("evidenceContext is invalid");
        }
        if (idempotencyKey == null
                || idempotencyKey.length() < 16
                || idempotencyKey.length() > 128
                || !idempotencyKey.matches("^[A-Za-z0-9._~-]+$")) {
            throw new IllegalArgumentException("idempotencyKey is invalid");
        }
    }

    public enum Decision {
        ACCEPT,
        WITHDRAW
    }

    public enum Language {
        en,
        ar
    }
}
