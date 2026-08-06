package com.minduel.common.language;

import com.minduel.common.error.DomainException;
import com.minduel.common.error.ErrorCode;
import java.util.Objects;
import java.util.UUID;

/**
 * Domain guards rejecting cross-language combinations (ticket 2327 / KB D-004).
 * Assessment, queue, recommendation, question and battle contexts must share one language.
 */
public final class LanguageIsolation {
    private LanguageIsolation() {}

    public static void requireSame(LanguageCode expected, LanguageCode actual, String context) {
        Objects.requireNonNull(expected, "expected");
        Objects.requireNonNull(actual, "actual");
        if (!expected.sameAs(actual)) {
            throw crossLanguage(context, expected.value(), actual.value());
        }
    }

    public static void requireSame(String expected, String actual, String context) {
        requireSame(LanguageCode.parseExplicit(expected), LanguageCode.parseExplicit(actual), context);
    }

    public static void requireSameLanguage(String... languages) {
        if (languages == null || languages.length == 0) {
            throw new IllegalArgumentException("languages required");
        }
        LanguageCode first = LanguageCode.parseExplicit(languages[0]);
        for (int i = 1; i < languages.length; i++) {
            requireSame(first, LanguageCode.parseExplicit(languages[i]), "multi-party");
        }
    }

    /** Assessment content language must match participant session language. */
    public static void assertAssessmentLanguage(String sessionLanguage, String assessmentLanguage) {
        requireSame(sessionLanguage, assessmentLanguage, "assessment");
    }

    /** Queue partition language must match actor and competition (when present). */
    public static void assertQueueLanguage(
            String actorLanguage, String partitionLanguage, String competitionLanguageOrNull) {
        requireSame(actorLanguage, partitionLanguage, "queue");
        if (competitionLanguageOrNull != null && !competitionLanguageOrNull.isBlank()) {
            requireSame(partitionLanguage, competitionLanguageOrNull, "queue-competition");
        }
    }

    /** Recommendation options must match pair language. */
    public static void assertRecommendationLanguage(String pairLanguage, String optionLanguage) {
        requireSame(pairLanguage, optionLanguage, "recommendation");
    }

    /** Question version language must match battle language. */
    public static void assertQuestionLanguage(String battleLanguage, String questionLanguage) {
        requireSame(battleLanguage, questionLanguage, "question");
    }

    /** Battle language is immutable and must match reservation / seats. */
    public static void assertBattleLanguage(String reservationLanguage, String battleLanguage) {
        requireSame(reservationLanguage, battleLanguage, "battle");
    }

    public static DomainException crossLanguage(String context, String expected, String actual) {
        return new DomainException(
                ErrorCode.LANGUAGE_UNSUPPORTED,
                java.util.Map.of(
                        "field", "language",
                        "language", actual == null ? "" : actual,
                        "operation", context == null ? "language_isolation" : context,
                        "resource", expected == null ? "" : expected),
                UUID.randomUUID(),
                null);
    }
}
