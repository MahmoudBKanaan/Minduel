package com.minduel.consent.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

public record PolicyDocument(
        UUID id,
        String policyType,
        String version,
        String lifecycle,
        Optional<Instant> publishedAt,
        Optional<Instant> effectiveAt,
        String contentHash,
        UUID createdBy,
        Optional<UUID> approvedBy) {
    public PolicyDocument {
        Objects.requireNonNull(id, "id");
        policyType = requireNonBlank(policyType, "policyType");
        version = requireNonBlank(version, "version");
        lifecycle =
                PolicyLifecycle.parse(requireNonBlank(lifecycle, "lifecycle")).name();
        publishedAt = Objects.requireNonNull(publishedAt, "publishedAt");
        effectiveAt = Objects.requireNonNull(effectiveAt, "effectiveAt");
        contentHash = Objects.requireNonNull(contentHash, "contentHash");
        Objects.requireNonNull(createdBy, "createdBy");
        approvedBy = Objects.requireNonNull(approvedBy, "approvedBy");
        if (!contentHash.matches("[0-9a-f]{64}")) {
            throw new IllegalArgumentException("contentHash must be a lowercase SHA-256 value");
        }
        if (approvedBy.filter(createdBy::equals).isPresent()) {
            throw new IllegalArgumentException("creator and approver must differ");
        }
        // A compact record constructor assigns fields only after this body completes,
        // so calling the instance accessor here would parse the still-null field.
        PolicyLifecycle stage = PolicyLifecycle.parse(lifecycle);
        if (stage != PolicyLifecycle.DRAFT && approvedBy.isEmpty()) {
            throw new IllegalArgumentException("non-draft policies require approvedBy");
        }
        if (stage == PolicyLifecycle.PUBLISHED
                || stage == PolicyLifecycle.SUPERSEDED
                || stage == PolicyLifecycle.RETIRED) {
            // Publication timestamps required once active or past-active (retired may retire from approved).
            if (stage == PolicyLifecycle.PUBLISHED || stage == PolicyLifecycle.SUPERSEDED) {
                if (publishedAt.isEmpty() || effectiveAt.isEmpty()) {
                    throw new IllegalArgumentException("published policies require publishedAt and effectiveAt");
                }
            }
        }
    }

    public PolicyLifecycle policyLifecycle() {
        return PolicyLifecycle.parse(lifecycle);
    }

    public static PolicyDocument draft(UUID id, String policyType, String version, String contentHash, UUID createdBy) {
        return new PolicyDocument(
                id,
                policyType,
                version,
                PolicyLifecycle.DRAFT.name(),
                Optional.empty(),
                Optional.empty(),
                contentHash,
                createdBy,
                Optional.empty());
    }

    /** Draft → review (APPROVED). Approver must differ from creator. */
    public PolicyDocument submitForReview(UUID approverId) {
        Objects.requireNonNull(approverId, "approverId");
        requireTransition(PolicyLifecycle.APPROVED);
        if (approverId.equals(createdBy)) {
            throw new IllegalArgumentException("creator and approver must differ");
        }
        return new PolicyDocument(
                id,
                policyType,
                version,
                PolicyLifecycle.APPROVED.name(),
                publishedAt,
                effectiveAt,
                contentHash,
                createdBy,
                Optional.of(approverId));
    }

    /** Review → active (PUBLISHED). */
    public PolicyDocument activate(Instant publishedAt, Instant effectiveAt) {
        Objects.requireNonNull(publishedAt, "publishedAt");
        Objects.requireNonNull(effectiveAt, "effectiveAt");
        requireTransition(PolicyLifecycle.PUBLISHED);
        if (effectiveAt.isBefore(publishedAt)) {
            throw new IllegalArgumentException("effectiveAt must not precede publishedAt");
        }
        return new PolicyDocument(
                id,
                policyType,
                version,
                PolicyLifecycle.PUBLISHED.name(),
                Optional.of(publishedAt),
                Optional.of(effectiveAt),
                contentHash,
                createdBy,
                approvedBy);
    }

    /** Active → superseded. */
    public PolicyDocument supersede() {
        requireTransition(PolicyLifecycle.SUPERSEDED);
        return new PolicyDocument(
                id,
                policyType,
                version,
                PolicyLifecycle.SUPERSEDED.name(),
                publishedAt,
                effectiveAt,
                contentHash,
                createdBy,
                approvedBy);
    }

    /** Active or superseded → retired; approved may retire without publishing. */
    public PolicyDocument retire() {
        requireTransition(PolicyLifecycle.RETIRED);
        return new PolicyDocument(
                id,
                policyType,
                version,
                PolicyLifecycle.RETIRED.name(),
                publishedAt,
                effectiveAt,
                contentHash,
                createdBy,
                approvedBy);
    }

    private void requireTransition(PolicyLifecycle target) {
        PolicyLifecycle current = policyLifecycle();
        if (!current.canTransitionTo(target)) {
            throw new IllegalStateException("Illegal policy lifecycle transition " + current + " → " + target);
        }
    }

    private static String requireNonBlank(String value, String name) {
        String required = Objects.requireNonNull(value, name);
        if (required.isBlank()) {
            throw new IllegalArgumentException(name + " must not be blank");
        }
        return required;
    }
}
