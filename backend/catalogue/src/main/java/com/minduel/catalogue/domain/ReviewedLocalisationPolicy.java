package com.minduel.catalogue.domain;

import com.minduel.common.language.LanguageCode;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

/**
 * Arabic (and English) catalogue/assessment wording must be independently reviewed content
 * versions — never runtime machine translation (ticket 2329 / KB D-023 / §13).
 */
public final class ReviewedLocalisationPolicy {
    public static final String ORIGIN_HUMAN_REVIEWED = "HUMAN_REVIEWED";
    public static final String ORIGIN_MACHINE_TRANSLATION = "MACHINE_TRANSLATION";

    private ReviewedLocalisationPolicy() {}

    /**
     * @param language content language
     * @param origin production source marker (must be HUMAN_REVIEWED for live content)
     * @param reviewerId staff reviewer that approved this language version
     * @param contentVersionId competition/question/assessment version id
     */
    public static void assertIndependentReviewedVersion(
            String language, String origin, UUID reviewerId, UUID contentVersionId) {
        LanguageCode code = LanguageCode.parseExplicit(language);
        Objects.requireNonNull(contentVersionId, "contentVersionId");
        if (reviewerId == null) {
            throw new IllegalArgumentException(
                    code.value() + " content version requires an independent human reviewer");
        }
        String normalizedOrigin =
                Objects.requireNonNull(origin, "origin").strip().toUpperCase(Locale.ROOT);
        if (ORIGIN_MACHINE_TRANSLATION.equals(normalizedOrigin)
                || normalizedOrigin.contains("MT")
                || normalizedOrigin.contains("MACHINE")
                || normalizedOrigin.contains("AUTO_TRANSLAT")) {
            throw new IllegalArgumentException("runtime or machine translation is forbidden for "
                    + code.value()
                    + " content; use an independently reviewed content version");
        }
        if (!ORIGIN_HUMAN_REVIEWED.equals(normalizedOrigin)
                && !normalizedOrigin.equals("AUTHOR_REVIEWED")
                && !normalizedOrigin.equals("TWO_PERSON_REVIEWED")) {
            throw new IllegalArgumentException("unsupported content origin for localisation: " + origin);
        }
    }

    /** Arabic assessment/competition/question records are first-class versions. */
    public static void assertArabicIsNotRuntimeTranslation(String origin, UUID reviewerId, UUID versionId) {
        assertIndependentReviewedVersion(LanguageCode.AR, origin, reviewerId, versionId);
    }

    public static boolean isHumanReviewedOrigin(String origin) {
        if (origin == null) {
            return false;
        }
        String n = origin.strip().toUpperCase(Locale.ROOT);
        return ORIGIN_HUMAN_REVIEWED.equals(n) || "AUTHOR_REVIEWED".equals(n) || "TWO_PERSON_REVIEWED".equals(n);
    }
}
