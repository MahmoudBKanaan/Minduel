package com.minduel.consent.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

public record ConsentRecord(
        UUID id,
        UUID accountId,
        String consentType,
        Optional<UUID> policyDocumentId,
        String decision,
        String language,
        Instant recordedAt,
        String source,
        String evidenceJson) {
    public ConsentRecord {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(accountId, "accountId");
        consentType =
                PolicyType.parse(requireNonBlank(consentType, "consentType")).name();
        policyDocumentId = Objects.requireNonNull(policyDocumentId, "policyDocumentId");
        decision = ConsentDecision.parse(decision).name();
        if (!"en".equals(language) && !"ar".equals(language)) {
            throw new IllegalArgumentException("language must be en or ar");
        }
        Objects.requireNonNull(recordedAt, "recordedAt");
        source = requireNonBlank(source, "source");
        evidenceJson = requireNonBlank(evidenceJson, "evidenceJson");
    }

    public PolicyType policyType() {
        return PolicyType.parse(consentType);
    }

    public ConsentDecision consentDecision() {
        return ConsentDecision.parse(decision);
    }

    /** Immutable effective snapshot for this append-only record. */
    public ConsentDecision.Effective asEffective() {
        return ConsentDecision.Effective.fromRecord(this);
    }

    private static String requireNonBlank(String value, String name) {
        String required = Objects.requireNonNull(value, name);
        if (required.isBlank()) {
            throw new IllegalArgumentException(name + " must not be blank");
        }
        return required;
    }
}
