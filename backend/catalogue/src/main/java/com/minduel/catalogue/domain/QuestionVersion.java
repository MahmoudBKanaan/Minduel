package com.minduel.catalogue.domain;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Governed language-specific question version (KB §13.3): one language, wording, scoring guidance,
 * tags, affinity target, difficulty, safety, source, licence and separated author/approver with
 * content hash.
 */
public record QuestionVersion(
        UUID id,
        UUID questionId,
        int version,
        String language,
        String lifecycle,
        String wording,
        String scoringGuidance,
        List<String> tags,
        float[] affinityTarget,
        boolean neutralAffinityTarget,
        String affinityAlgorithmVersion,
        String difficulty,
        String safetyClass,
        String sourceRef,
        String licenceRef,
        String contentHash,
        UUID authorId,
        UUID approverId,
        Instant activatedAt) {
    private static final Pattern SHA_256 = Pattern.compile("^[0-9a-f]{64}$");
    private static final Pattern HTML = Pattern.compile("<[^>]+>", Pattern.CASE_INSENSITIVE);
    public static final int AFFINITY_DIMENSIONS = 32;

    public QuestionVersion {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(questionId, "questionId");
        if (version < 1) {
            throw new IllegalArgumentException("version must be positive");
        }
        language = required(language, 2, "language");
        if (!language.equals("en") && !language.equals("ar")) {
            throw new IllegalArgumentException("language must be en or ar");
        }
        ContentLifecycle stage = ContentLifecycle.parse(lifecycle);
        lifecycle = stage.name();
        wording = plainText(wording, false, "wording");
        scoringGuidance = plainText(scoringGuidance, false, "scoringGuidance");
        tags = normalizeTags(tags);
        if (neutralAffinityTarget) {
            if (affinityTarget != null) {
                throw new IllegalArgumentException("neutral affinity target must not carry values");
            }
            affinityTarget = null;
        } else if (affinityTarget != null) {
            affinityTarget = copyTarget(affinityTarget);
        }
        if (affinityTarget != null || neutralAffinityTarget) {
            affinityAlgorithmVersion = required(
                    affinityAlgorithmVersion == null ? "affinity-v1" : affinityAlgorithmVersion,
                    40,
                    "affinityAlgorithmVersion");
        } else {
            affinityAlgorithmVersion = null;
        }
        difficulty = required(difficulty, 20, "difficulty");
        safetyClass = required(safetyClass, 30, "safetyClass");
        sourceRef = required(sourceRef, 255, "sourceRef");
        licenceRef = required(licenceRef, 255, "licenceRef");
        contentHash = Objects.requireNonNull(contentHash, "contentHash").strip().toLowerCase(java.util.Locale.ROOT);
        if (!SHA_256.matcher(contentHash).matches()) {
            throw new IllegalArgumentException("contentHash must be lowercase SHA-256");
        }
        Objects.requireNonNull(authorId, "authorId");
        if (approverId != null && approverId.equals(authorId)) {
            throw new IllegalArgumentException("author and approver must differ");
        }
        if (stage == ContentLifecycle.ACTIVE && (approverId == null || activatedAt == null)) {
            throw new IllegalArgumentException("active versions require approval and activation time");
        }
        if (stage == ContentLifecycle.APPROVED && approverId == null) {
            throw new IllegalArgumentException("approved versions require approverId");
        }
        // Full wording/target completeness is enforced when assembling a servable aggregate or on
        // activate(); identity rows loaded without localisation still validate as ACTIVE.
    }

    /**
     * Persistence-friendly identity without localisation/target attachments (related tables).
     * Wording defaults to a placeholder for non-active stages when not yet localised.
     */
    public static QuestionVersion identity(
            UUID id,
            UUID questionId,
            int version,
            String language,
            String lifecycle,
            String difficulty,
            String safetyClass,
            String scoringGuidance,
            String sourceRef,
            String licenceRef,
            String contentHash,
            UUID authorId,
            UUID approverId,
            Instant activatedAt) {
        String stage = ContentLifecycle.parse(lifecycle).name();
        String wording = "PENDING_LOCALISATION";
        if (ContentLifecycle.parse(stage) == ContentLifecycle.ACTIVE) {
            // Active rows in DB always have localisation elsewhere; identity mapping uses guidance
            // as interim wording only for domain construction of non-display use.
            wording = scoringGuidance;
        }
        return new QuestionVersion(
                id,
                questionId,
                version,
                language,
                stage,
                wording,
                scoringGuidance,
                List.of(),
                null,
                false,
                null,
                difficulty,
                safetyClass,
                sourceRef,
                licenceRef,
                contentHash,
                authorId,
                approverId,
                activatedAt);
    }

    public static QuestionVersion withLocalisationAndTarget(
            QuestionVersion base, QuestionLocalisation localisation, QuestionAffinityTarget target) {
        Objects.requireNonNull(base, "base");
        Objects.requireNonNull(localisation, "localisation");
        Objects.requireNonNull(target, "target");
        if (!localisation.questionVersionId().equals(base.id())
                || !target.questionVersionId().equals(base.id())) {
            throw new IllegalArgumentException("localisation and target must belong to this version");
        }
        return new QuestionVersion(
                base.id(),
                base.questionId(),
                base.version(),
                base.language(),
                base.lifecycle(),
                localisation.wording(),
                base.scoringGuidance(),
                localisation.tags(),
                target.values(),
                target.neutral(),
                target.algorithmVersion(),
                base.difficulty(),
                base.safetyClass(),
                base.sourceRef(),
                base.licenceRef(),
                base.contentHash(),
                base.authorId(),
                base.approverId(),
                base.activatedAt());
    }

    public ContentLifecycle stage() {
        return ContentLifecycle.parse(lifecycle);
    }

    public boolean hasAffinityTarget() {
        return affinityTarget != null || neutralAffinityTarget;
    }

    @Override
    public List<String> tags() {
        return List.copyOf(tags);
    }

    @Override
    public float[] affinityTarget() {
        return affinityTarget == null ? null : Arrays.copyOf(affinityTarget, affinityTarget.length);
    }

    public QuestionVersion transitionTo(ContentLifecycle target) {
        stage().requireTransition(target);
        Instant nextActivated = activatedAt;
        if (target == ContentLifecycle.ACTIVE) {
            if (approverId == null) {
                throw new IllegalStateException("activation requires approver");
            }
            if (affinityTarget == null && !neutralAffinityTarget) {
                throw new IllegalStateException("activation requires affinity target");
            }
            nextActivated = activatedAt == null ? Instant.now() : activatedAt;
        }
        return new QuestionVersion(
                id,
                questionId,
                version,
                language,
                target.name(),
                wording,
                scoringGuidance,
                tags,
                affinityTarget,
                neutralAffinityTarget,
                affinityAlgorithmVersion,
                difficulty,
                safetyClass,
                sourceRef,
                licenceRef,
                contentHash,
                authorId,
                approverId,
                nextActivated);
    }

    public QuestionVersion approve(UUID approver) {
        Objects.requireNonNull(approver, "approver");
        if (approver.equals(authorId)) {
            throw new IllegalArgumentException("author cannot approve own work");
        }
        stage().requireTransition(ContentLifecycle.APPROVED);
        return new QuestionVersion(
                id,
                questionId,
                version,
                language,
                ContentLifecycle.APPROVED.name(),
                wording,
                scoringGuidance,
                tags,
                affinityTarget,
                neutralAffinityTarget,
                affinityAlgorithmVersion,
                difficulty,
                safetyClass,
                sourceRef,
                licenceRef,
                contentHash,
                authorId,
                approver,
                activatedAt);
    }

    public QuestionVersion activate(Instant at) {
        Objects.requireNonNull(at, "activatedAt");
        stage().requireTransition(ContentLifecycle.ACTIVE);
        if (approverId == null) {
            throw new IllegalStateException("activation requires prior approval");
        }
        if (affinityTarget == null && !neutralAffinityTarget) {
            throw new IllegalStateException("activation requires affinity target");
        }
        return new QuestionVersion(
                id,
                questionId,
                version,
                language,
                ContentLifecycle.ACTIVE.name(),
                wording,
                scoringGuidance,
                tags,
                affinityTarget,
                neutralAffinityTarget,
                affinityAlgorithmVersion,
                difficulty,
                safetyClass,
                sourceRef,
                licenceRef,
                contentHash,
                authorId,
                approverId,
                at);
    }

    public QuestionVersion suspend() {
        return transitionTo(ContentLifecycle.SUSPENDED);
    }

    public QuestionVersion retire() {
        return transitionTo(ContentLifecycle.RETIRED);
    }

    private static List<String> normalizeTags(List<String> tags) {
        if (tags == null || tags.isEmpty()) {
            return List.of();
        }
        return tags.stream().map(t -> plainText(t, false, "tag")).toList();
    }

    private static float[] copyTarget(float[] values) {
        if (values.length != AFFINITY_DIMENSIONS) {
            throw new IllegalArgumentException("affinityTarget must contain exactly 32 values");
        }
        for (float value : values) {
            if (!Float.isFinite(value) || value < -1.0f || value > 1.0f) {
                throw new IllegalArgumentException("affinityTarget values must be finite in [-1, 1]");
            }
        }
        return Arrays.copyOf(values, values.length);
    }

    private static String plainText(String value, boolean nullable, String name) {
        if (value == null && nullable) {
            return null;
        }
        String normalized = Objects.requireNonNull(value, name).trim();
        if (normalized.isEmpty() || HTML.matcher(normalized).find()) {
            throw new IllegalArgumentException(name + " must be nonempty plain text");
        }
        return normalized;
    }

    private static String required(String value, int maximumLength, String name) {
        String normalized = Objects.requireNonNull(value, name).trim();
        if (normalized.isEmpty() || normalized.length() > maximumLength) {
            throw new IllegalArgumentException(name + " has an invalid length");
        }
        return normalized;
    }
}
