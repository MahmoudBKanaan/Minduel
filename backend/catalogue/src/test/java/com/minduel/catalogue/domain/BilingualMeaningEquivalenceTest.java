package com.minduel.catalogue.domain;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.catalogue.domain.BilingualMeaningEquivalence.ContentKind;
import com.minduel.common.language.LanguageCode;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Ticket 2351 — same conceptual assessment item, competition and question versions have reviewed
 * meaning-equivalence records in both languages.
 */
class BilingualMeaningEquivalenceTest {

    @Test
    void assessmentItemCompetitionAndQuestionHaveEquivalenceRecords() {
        UUID reviewer = UUID.randomUUID();
        List<BilingualMeaningEquivalence> records = List.of(
                BilingualMeaningEquivalence.reviewed(
                        UUID.randomUUID(),
                        ContentKind.ASSESSMENT_ITEM,
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        reviewer,
                        "Meaning matched by bilingual reviewer"),
                BilingualMeaningEquivalence.reviewed(
                        UUID.randomUUID(),
                        ContentKind.COMPETITION,
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        reviewer,
                        "Competition intent equivalent"),
                BilingualMeaningEquivalence.reviewed(
                        UUID.randomUUID(),
                        ContentKind.QUESTION,
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        reviewer,
                        "Question prompt equivalent"));

        assertEquals(3, records.size());
        records.forEach(r -> {
            assertTrue(r.isReviewedEquivalent());
            assertDoesNotThrow(r::assertReadyForProduction);
            assertEquals(r.englishVersionId(), r.versionFor(LanguageCode.en()));
            assertEquals(r.arabicVersionId(), r.versionFor(LanguageCode.ar()));
        });
    }

    @Test
    void rejectsIdenticalVersionIdsAndUnreviewedStatus() {
        UUID id = UUID.randomUUID();
        assertThrows(
                IllegalArgumentException.class,
                () -> BilingualMeaningEquivalence.reviewed(
                        UUID.randomUUID(), ContentKind.QUESTION, id, id, UUID.randomUUID(), "bad"));
        BilingualMeaningEquivalence pending = new BilingualMeaningEquivalence(
                UUID.randomUUID(),
                ContentKind.COMPETITION,
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                BilingualMeaningEquivalence.STATUS_PENDING,
                "");
        assertThrows(IllegalStateException.class, pending::assertReadyForProduction);
    }
}
