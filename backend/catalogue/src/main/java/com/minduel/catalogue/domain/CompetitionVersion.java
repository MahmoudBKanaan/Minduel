package com.minduel.catalogue.domain;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Governed language-specific competition version (KB §13.2): one language, affinity vector,
 * difficulty, duration, content warnings, safety class, author, approver and immutable content hash.
 */
public record CompetitionVersion(
        UUID id,
        UUID competitionId,
        int version,
        String language,
        String lifecycle,
        String difficulty,
        int durationMinutes,
        List<String> contentWarnings,
        String safetyClass,
        float[] affinityVector,
        String algorithmVersion,
        String contentHash,
        UUID authorId,
        UUID approverId,
        Instant activatedAt) {
    private static final Pattern SHA_256 = Pattern.compile("^[0-9a-f]{64}$");
    public static final int AFFINITY_DIMENSIONS = 32;

    public CompetitionVersion {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(competitionId, "competitionId");
        if (version < 1) {
            throw new IllegalArgumentException("version must be positive");
        }
        language = required(language, 2, "language");
        if (!language.equals("en") && !language.equals("ar")) {
            throw new IllegalArgumentException("language must be en or ar");
        }
        ContentLifecycle stage = ContentLifecycle.parse(lifecycle);
        lifecycle = stage.name();
        difficulty = required(difficulty, 20, "difficulty");
        if (durationMinutes < 1) {
            throw new IllegalArgumentException("durationMinutes must be positive");
        }
        contentWarnings = normalizeWarnings(contentWarnings);
        safetyClass = required(safetyClass, 30, "safetyClass");
        affinityVector = copyVector(affinityVector);
        if (affinityVector != null) {
            algorithmVersion = required(algorithmVersion, 40, "algorithmVersion");
        } else if (algorithmVersion != null && !algorithmVersion.isBlank()) {
            algorithmVersion = required(algorithmVersion, 40, "algorithmVersion");
        } else {
            algorithmVersion = null;
        }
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
        // Affinity vector completeness is required on activate() / withVectorAndWarnings for service.
    }

    /**
     * Persistence-friendly constructor without embedded vector/warnings (loaded via related tables).
     */
    public static CompetitionVersion identity(
            UUID id,
            UUID competitionId,
            int version,
            String language,
            String lifecycle,
            String difficulty,
            int durationMinutes,
            String safetyClass,
            String contentHash,
            UUID authorId,
            UUID approverId,
            Instant activatedAt) {
        return new CompetitionVersion(
                id,
                competitionId,
                version,
                language,
                lifecycle,
                difficulty,
                durationMinutes,
                List.of(),
                safetyClass,
                null,
                null,
                contentHash,
                authorId,
                approverId,
                activatedAt);
    }

    /** Full domain model with warnings and affinity vector attached. */
    public static CompetitionVersion withVectorAndWarnings(
            CompetitionVersion base, List<String> contentWarnings, CompetitionVector vector) {
        Objects.requireNonNull(base, "base");
        Objects.requireNonNull(vector, "vector");
        if (!vector.competitionVersionId().equals(base.id())) {
            throw new IllegalArgumentException("vector must belong to this competition version");
        }
        return new CompetitionVersion(
                base.id(),
                base.competitionId(),
                base.version(),
                base.language(),
                base.lifecycle(),
                base.difficulty(),
                base.durationMinutes(),
                contentWarnings,
                base.safetyClass(),
                vector.values(),
                vector.algorithmVersion(),
                base.contentHash(),
                base.authorId(),
                base.approverId(),
                base.activatedAt());
    }

    public ContentLifecycle stage() {
        return ContentLifecycle.parse(lifecycle);
    }

    public boolean hasAffinityVector() {
        return affinityVector != null;
    }

    @Override
    public List<String> contentWarnings() {
        return List.copyOf(contentWarnings);
    }

    @Override
    public float[] affinityVector() {
        return affinityVector == null ? null : Arrays.copyOf(affinityVector, affinityVector.length);
    }

    public CompetitionVersion transitionTo(ContentLifecycle target) {
        stage().requireTransition(target);
        Instant nextActivated = activatedAt;
        UUID nextApprover = approverId;
        if (target == ContentLifecycle.ACTIVE) {
            if (approverId == null) {
                throw new IllegalStateException("activation requires approver");
            }
            if (affinityVector == null) {
                throw new IllegalStateException("activation requires affinity vector");
            }
            nextActivated = activatedAt == null ? Instant.now() : activatedAt;
        }
        if (target == ContentLifecycle.APPROVED && approverId == null) {
            throw new IllegalStateException("approval requires approverId");
        }
        return new CompetitionVersion(
                id,
                competitionId,
                version,
                language,
                target.name(),
                difficulty,
                durationMinutes,
                contentWarnings,
                safetyClass,
                affinityVector,
                algorithmVersion,
                contentHash,
                authorId,
                nextApprover,
                nextActivated);
    }

    public CompetitionVersion approve(UUID approver) {
        Objects.requireNonNull(approver, "approver");
        if (approver.equals(authorId)) {
            throw new IllegalArgumentException("author cannot approve own work");
        }
        stage().requireTransition(ContentLifecycle.APPROVED);
        return new CompetitionVersion(
                id,
                competitionId,
                version,
                language,
                ContentLifecycle.APPROVED.name(),
                difficulty,
                durationMinutes,
                contentWarnings,
                safetyClass,
                affinityVector,
                algorithmVersion,
                contentHash,
                authorId,
                approver,
                activatedAt);
    }

    public CompetitionVersion activate(Instant at) {
        Objects.requireNonNull(at, "activatedAt");
        stage().requireTransition(ContentLifecycle.ACTIVE);
        if (approverId == null) {
            throw new IllegalStateException("activation requires prior approval");
        }
        if (affinityVector == null) {
            throw new IllegalStateException("activation requires affinity vector");
        }
        return new CompetitionVersion(
                id,
                competitionId,
                version,
                language,
                ContentLifecycle.ACTIVE.name(),
                difficulty,
                durationMinutes,
                contentWarnings,
                safetyClass,
                affinityVector,
                algorithmVersion,
                contentHash,
                authorId,
                approverId,
                at);
    }

    public CompetitionVersion suspend() {
        return transitionTo(ContentLifecycle.SUSPENDED);
    }

    public CompetitionVersion retire() {
        return transitionTo(ContentLifecycle.RETIRED);
    }

    private static List<String> normalizeWarnings(List<String> warnings) {
        if (warnings == null || warnings.isEmpty()) {
            return List.of();
        }
        return warnings.stream()
                .map(w -> {
                    String text = Objects.requireNonNull(w, "contentWarning").trim();
                    if (text.isEmpty() || text.length() > 120) {
                        throw new IllegalArgumentException("contentWarning has an invalid length");
                    }
                    return text;
                })
                .toList();
    }

    private static float[] copyVector(float[] values) {
        if (values == null) {
            return null;
        }
        if (values.length != AFFINITY_DIMENSIONS) {
            throw new IllegalArgumentException("affinityVector must contain exactly 32 dimensions");
        }
        for (float value : values) {
            if (!Float.isFinite(value) || value < -1.0f || value > 1.0f) {
                throw new IllegalArgumentException("affinityVector values must be finite in [-1, 1]");
            }
        }
        return Arrays.copyOf(values, values.length);
    }

    private static String required(String value, int maximumLength, String name) {
        String normalized = Objects.requireNonNull(value, name).trim();
        if (normalized.isEmpty() || normalized.length() > maximumLength) {
            throw new IllegalArgumentException(name + " has an invalid length");
        }
        return normalized;
    }
}
