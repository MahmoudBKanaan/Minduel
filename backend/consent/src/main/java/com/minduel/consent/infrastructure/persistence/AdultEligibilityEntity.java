package com.minduel.consent.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Minimal adult-eligibility outcome; intentionally contains no birth date. */
@Entity
@Table(name = "adult_eligibility", schema = "minduel")
public class AdultEligibilityEntity {
    @Id
    @Column(name = "account_id", nullable = false, updatable = false)
    private UUID accountId;

    @Column(name = "eligible", nullable = false)
    private boolean eligible;

    @Column(name = "method", nullable = false, length = 30)
    private String method;

    @Column(name = "verified_at", nullable = false)
    private Instant verifiedAt;

    @Column(name = "expires_at")
    private Instant expiresAt;

    @Column(name = "evidence_reference", length = 255)
    private String evidenceReference;

    protected AdultEligibilityEntity() {}

    public AdultEligibilityEntity(
            UUID accountId,
            boolean eligible,
            String method,
            Instant verifiedAt,
            Instant expiresAt,
            String evidenceReference) {
        this.accountId = Objects.requireNonNull(accountId, "accountId");
        this.eligible = eligible;
        this.method = requireNonBlank(method, "method");
        this.verifiedAt = Objects.requireNonNull(verifiedAt, "verifiedAt");
        if (expiresAt != null && !expiresAt.isAfter(verifiedAt)) {
            throw new IllegalArgumentException("expiresAt must be after verifiedAt");
        }
        this.expiresAt = expiresAt;
        this.evidenceReference = evidenceReference == null
                ? null
                : requireNonBlank(evidenceReference, "evidenceReference");
    }

    public UUID getAccountId() {
        return accountId;
    }

    public boolean isEligible() {
        return eligible;
    }

    public String getMethod() {
        return method;
    }

    public Instant getVerifiedAt() {
        return verifiedAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public String getEvidenceReference() {
        return evidenceReference;
    }

    private static String requireNonBlank(String value, String name) {
        String required = Objects.requireNonNull(value, name);
        if (required.isBlank()) {
            throw new IllegalArgumentException(name + " must not be blank");
        }
        return required;
    }
}
