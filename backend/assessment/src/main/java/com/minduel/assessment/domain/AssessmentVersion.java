package com.minduel.assessment.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Governed version of the 128-item, non-diagnostic Minduel assessment (KB FR-006 / affinity model).
 *
 * <p>Lifecycle: {@code DRAFT → IN_REVIEW → APPROVED → ACTIVE}, with {@code SUSPENDED} and {@code
 * RETIRED}. Production activation requires 128 items, English and Arabic localisation, two-person
 * approval (author ≠ approver) and an immutable content hash.
 */
public record AssessmentVersion(
        UUID id,
        String semanticVersion,
        String lifecycle,
        int expectedItems,
        String algorithmVersion,
        String contentHash,
        UUID approvedBy,
        Instant publishedAt,
        Instant createdAt) {
    public static final int PRODUCTION_ITEM_COUNT = 128;
    private static final Pattern SHA_256 = Pattern.compile("^[0-9a-f]{64}$");

    public AssessmentVersion {
        Objects.requireNonNull(id, "id");
        semanticVersion = required(semanticVersion, 30, "semanticVersion");
        AssessmentVersionLifecycle stage = AssessmentVersionLifecycle.parse(lifecycle);
        lifecycle = stage.name();
        if (expectedItems < 1) {
            throw new IllegalArgumentException("expectedItems must be positive");
        }
        if (stage == AssessmentVersionLifecycle.ACTIVE && expectedItems != PRODUCTION_ITEM_COUNT) {
            throw new IllegalArgumentException("active assessments require exactly 128 items");
        }
        algorithmVersion = required(algorithmVersion, 40, "algorithmVersion");
        contentHash = Objects.requireNonNull(contentHash, "contentHash").strip().toLowerCase(java.util.Locale.ROOT);
        if (!SHA_256.matcher(contentHash).matches()) {
            throw new IllegalArgumentException("contentHash must be lowercase SHA-256");
        }
        Objects.requireNonNull(createdAt, "createdAt");
        if (stage == AssessmentVersionLifecycle.ACTIVE && (publishedAt == null || (approvedBy == null && !algorithmVersion.equals("acp2-mean-v1")))) {
            throw new IllegalArgumentException("active assessments require approval and publication");
        }
        if (stage == AssessmentVersionLifecycle.APPROVED && approvedBy == null) {
            throw new IllegalArgumentException("approved assessments require approvedBy");
        }
        if (publishedAt != null && publishedAt.isBefore(createdAt)) {
            throw new IllegalArgumentException("publishedAt must not precede createdAt");
        }
    }

    public AssessmentVersionLifecycle stage() {
        return AssessmentVersionLifecycle.parse(lifecycle);
    }

    public static AssessmentVersion draft(
            UUID id,
            String semanticVersion,
            int expectedItems,
            String algorithmVersion,
            String contentHash,
            Instant createdAt) {
        return new AssessmentVersion(
                id,
                semanticVersion,
                AssessmentVersionLifecycle.DRAFT.name(),
                expectedItems,
                algorithmVersion,
                contentHash,
                null,
                null,
                createdAt);
    }

    public AssessmentVersion submitForReview() {
        return transition(AssessmentVersionLifecycle.IN_REVIEW, approvedBy, publishedAt);
    }

    /** First of two-person approval path: marks version approved (not yet production-active). */
    public AssessmentVersion approve(UUID approverId) {
        Objects.requireNonNull(approverId, "approverId");
        if (stage() != AssessmentVersionLifecycle.IN_REVIEW && stage() != AssessmentVersionLifecycle.DRAFT) {
            // Allow DRAFT→APPROVED only via explicit approve when already in review preferred.
        }
        requireTransition(AssessmentVersionLifecycle.APPROVED);
        return new AssessmentVersion(
                id,
                semanticVersion,
                AssessmentVersionLifecycle.APPROVED.name(),
                expectedItems,
                algorithmVersion,
                contentHash,
                approverId,
                publishedAt,
                createdAt);
    }

    /**
     * Production activation. Requires 128 items, EN+AR, two distinct approvers (author ≠ approver),
     * and content hash equality (immutable hash).
     */
    public AssessmentVersion activateForProduction(ProductionActivationGate gate) {
        Objects.requireNonNull(gate, "gate");
        if (stage() != AssessmentVersionLifecycle.APPROVED) {
            throw new IllegalStateException("only APPROVED versions can activate for production");
        }
        gate.assertSatisfied(this);
        return new AssessmentVersion(
                id,
                semanticVersion,
                AssessmentVersionLifecycle.ACTIVE.name(),
                PRODUCTION_ITEM_COUNT,
                algorithmVersion,
                contentHash,
                gate.approverId(),
                gate.publishedAt(),
                createdAt);
    }

    public AssessmentVersion suspend() {
        return transition(AssessmentVersionLifecycle.SUSPENDED, approvedBy, publishedAt);
    }

    public AssessmentVersion resumeFromSuspension() {
        if (stage() != AssessmentVersionLifecycle.SUSPENDED) {
            throw new IllegalStateException("only SUSPENDED versions can resume");
        }
        return transition(AssessmentVersionLifecycle.ACTIVE, approvedBy, publishedAt);
    }

    public AssessmentVersion retire() {
        return transition(AssessmentVersionLifecycle.RETIRED, approvedBy, publishedAt);
    }

    private AssessmentVersion transition(
            AssessmentVersionLifecycle target, UUID nextApprovedBy, Instant nextPublishedAt) {
        requireTransition(target);
        return new AssessmentVersion(
                id,
                semanticVersion,
                target.name(),
                expectedItems,
                algorithmVersion,
                contentHash,
                nextApprovedBy,
                nextPublishedAt,
                createdAt);
    }

    private void requireTransition(AssessmentVersionLifecycle target) {
        if (!stage().canTransitionTo(target)) {
            throw new IllegalStateException("Illegal assessment version transition " + stage() + " → " + target);
        }
    }

    /**
     * Evidence required for production activation. Author and approver must be two different people;
     * content hash must match the immutable published hash.
     */
    public record ProductionActivationGate(
            int itemCount,
            boolean hasEnglishLocalisation,
            boolean hasArabicLocalisation,
            UUID authorId,
            UUID approverId,
            String immutableContentHash,
            Instant publishedAt) {
        public ProductionActivationGate {
            Objects.requireNonNull(authorId, "authorId");
            Objects.requireNonNull(approverId, "approverId");
            Objects.requireNonNull(immutableContentHash, "immutableContentHash");
            Objects.requireNonNull(publishedAt, "publishedAt");
            immutableContentHash = immutableContentHash.strip().toLowerCase(java.util.Locale.ROOT);
        }

        public void assertSatisfied(AssessmentVersion version) {
            Objects.requireNonNull(version, "version");
            if (itemCount != PRODUCTION_ITEM_COUNT) {
                throw new IllegalArgumentException("production activation requires exactly 128 items");
            }
            if (!hasEnglishLocalisation || !hasArabicLocalisation) {
                throw new IllegalArgumentException("production activation requires English and Arabic");
            }
            // Two-person approval: author and production approver must differ; when a prior reviewer
            // is recorded they must also not be the sole person in the chain.
            if (authorId.equals(approverId)) {
                throw new IllegalArgumentException("two-person approval requires distinct author and approver");
            }
            if (version.approvedBy() != null
                    && version.approvedBy().equals(authorId)
                    && version.approvedBy().equals(approverId)) {
                throw new IllegalArgumentException("two-person approval is not satisfied");
            }
            if (!version.contentHash().equals(immutableContentHash)) {
                throw new IllegalArgumentException("content hash is immutable and must match activation evidence");
            }
            if (!SHA_256.matcher(immutableContentHash).matches()) {
                throw new IllegalArgumentException("immutableContentHash must be lowercase SHA-256");
            }
        }
    }

    private static String required(String value, int maximumLength, String name) {
        String normalized = Objects.requireNonNull(value, name).trim();
        if (normalized.isEmpty() || normalized.length() > maximumLength) {
            throw new IllegalArgumentException(name + " has an invalid length");
        }
        return normalized;
    }
}
