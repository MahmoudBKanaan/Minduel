package com.minduel.common.language;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.minduel.common.error.DomainException;
import org.junit.jupiter.api.Test;

/** Ticket 2327 — cross-language combinations are rejected. */
class LanguageIsolationTest {

    @Test
    void acceptsMatchingLanguages() {
        assertDoesNotThrow(() -> LanguageIsolation.assertAssessmentLanguage("en", "en"));
        assertDoesNotThrow(() -> LanguageIsolation.assertQueueLanguage("ar", "ar", "ar"));
        assertDoesNotThrow(() -> LanguageIsolation.assertQuestionLanguage("en", "en"));
        assertDoesNotThrow(() -> LanguageIsolation.assertBattleLanguage("ar", "ar"));
        assertDoesNotThrow(() -> LanguageIsolation.assertRecommendationLanguage("en", "en"));
    }

    @Test
    void rejectsCrossLanguageAssessmentQueueQuestionBattle() {
        assertThrows(DomainException.class, () -> LanguageIsolation.assertAssessmentLanguage("en", "ar"));
        assertThrows(DomainException.class, () -> LanguageIsolation.assertQueueLanguage("en", "ar", null));
        assertThrows(DomainException.class, () -> LanguageIsolation.assertQueueLanguage("en", "en", "ar"));
        assertThrows(DomainException.class, () -> LanguageIsolation.assertRecommendationLanguage("en", "ar"));
        assertThrows(DomainException.class, () -> LanguageIsolation.assertQuestionLanguage("ar", "en"));
        assertThrows(DomainException.class, () -> LanguageIsolation.assertBattleLanguage("en", "ar"));
    }

    @Test
    void requireSameLanguageVarArgs() {
        assertDoesNotThrow(() -> LanguageIsolation.requireSameLanguage("en", "en", "en"));
        assertThrows(DomainException.class, () -> LanguageIsolation.requireSameLanguage("en", "en", "ar"));
    }
}
