package com.minduel.catalogue.domain;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Ticket 2329 — Arabic content is independently reviewed, not runtime MT. */
class ReviewedLocalisationPolicyTest {

    @Test
    void acceptsHumanReviewedArabic() {
        UUID reviewer = UUID.randomUUID();
        UUID version = UUID.randomUUID();
        assertDoesNotThrow(() -> ReviewedLocalisationPolicy.assertArabicIsNotRuntimeTranslation(
                ReviewedLocalisationPolicy.ORIGIN_HUMAN_REVIEWED, reviewer, version));
        assertTrue(ReviewedLocalisationPolicy.isHumanReviewedOrigin("TWO_PERSON_REVIEWED"));
    }

    @Test
    void rejectsMachineTranslationOrigins() {
        UUID reviewer = UUID.randomUUID();
        UUID version = UUID.randomUUID();
        assertThrows(
                IllegalArgumentException.class,
                () -> ReviewedLocalisationPolicy.assertArabicIsNotRuntimeTranslation(
                        ReviewedLocalisationPolicy.ORIGIN_MACHINE_TRANSLATION, reviewer, version));
        assertThrows(
                IllegalArgumentException.class,
                () -> ReviewedLocalisationPolicy.assertIndependentReviewedVersion(
                        "ar", "AUTO_TRANSLATED", reviewer, version));
        assertFalse(ReviewedLocalisationPolicy.isHumanReviewedOrigin("MACHINE_TRANSLATION"));
    }

    @Test
    void requiresReviewer() {
        assertThrows(
                IllegalArgumentException.class,
                () -> ReviewedLocalisationPolicy.assertIndependentReviewedVersion(
                        "en", ReviewedLocalisationPolicy.ORIGIN_HUMAN_REVIEWED, null, UUID.randomUUID()));
    }
}
