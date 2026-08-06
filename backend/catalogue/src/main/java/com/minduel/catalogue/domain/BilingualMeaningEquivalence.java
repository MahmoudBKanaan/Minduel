package com.minduel.catalogue.domain;

import com.minduel.common.language.LanguageCode;
import java.util.Objects;
import java.util.UUID;

/**
 * Reviewed meaning-equivalence between EN and AR conceptual content versions (ticket 2351 / KB D-023 / §13 / §34).
 *
 * <p>The same conceptual assessment item, competition or question must have independently reviewed
 * language versions linked by a stable conceptual id — not runtime machine translation.
 */
public record BilingualMeaningEquivalence(
        UUID conceptualId,
        ContentKind kind,
        UUID englishVersionId,
        UUID arabicVersionId,
        UUID equivalenceReviewerId,
        String reviewStatus,
        String notes) {
    public static final String STATUS_REVIEWED = "REVIEWED_EQUIVALENT";
    public static final String STATUS_PENDING = "PENDING_REVIEW";
    public static final String STATUS_REJECTED = "NOT_EQUIVALENT";

    public enum ContentKind {
        ASSESSMENT_ITEM,
        COMPETITION,
        QUESTION
    }

    public BilingualMeaningEquivalence {
        Objects.requireNonNull(conceptualId, "conceptualId");
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(englishVersionId, "englishVersionId");
        Objects.requireNonNull(arabicVersionId, "arabicVersionId");
        Objects.requireNonNull(equivalenceReviewerId, "equivalenceReviewerId");
        Objects.requireNonNull(reviewStatus, "reviewStatus");
        if (englishVersionId.equals(arabicVersionId)) {
            throw new IllegalArgumentException("EN and AR version ids must differ");
        }
        reviewStatus = reviewStatus.strip().toUpperCase(java.util.Locale.ROOT);
        notes = notes == null ? "" : notes.strip();
    }

    public static BilingualMeaningEquivalence reviewed(
            UUID conceptualId,
            ContentKind kind,
            UUID englishVersionId,
            UUID arabicVersionId,
            UUID reviewerId,
            String notes) {
        return new BilingualMeaningEquivalence(
                conceptualId, kind, englishVersionId, arabicVersionId, reviewerId, STATUS_REVIEWED, notes);
    }

    public boolean isReviewedEquivalent() {
        return STATUS_REVIEWED.equals(reviewStatus);
    }

    public UUID versionFor(LanguageCode language) {
        Objects.requireNonNull(language, "language");
        return language.isArabic() ? arabicVersionId : englishVersionId;
    }

    public void assertReadyForProduction() {
        if (!isReviewedEquivalent()) {
            throw new IllegalStateException(
                    "conceptual " + kind + " " + conceptualId + " lacks reviewed EN/AR equivalence");
        }
        if (equivalenceReviewerId == null) {
            throw new IllegalStateException("equivalence reviewer required");
        }
    }
}
