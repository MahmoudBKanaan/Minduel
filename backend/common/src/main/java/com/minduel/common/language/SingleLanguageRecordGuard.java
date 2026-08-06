package com.minduel.common.language;

import java.util.Objects;

/**
 * Every queue, match, battle and served content record contains exactly one language and rejects
 * mixed-language mutation attempts (ticket 2352 / KB D-004).
 */
public final class SingleLanguageRecordGuard {
    private SingleLanguageRecordGuard() {}

    public static LanguageCode requireExactlyOne(String language) {
        return LanguageCode.parseExplicit(language);
    }

    /**
     * Immutable language field: only same-language "updates" are allowed (no-op). Changing language
     * requires a new record/version.
     */
    public static LanguageCode rejectMixedMutation(String currentLanguage, String proposedLanguage) {
        LanguageCode current = requireExactlyOne(currentLanguage);
        LanguageCode proposed = requireExactlyOne(proposedLanguage);
        if (!current.sameAs(proposed)) {
            throw LanguageIsolation.crossLanguage("single_language_mutation", current.value(), proposed.value());
        }
        return current;
    }

    public static void assertRecordLanguage(String entityType, String language) {
        Objects.requireNonNull(entityType, "entityType");
        requireExactlyOne(language);
    }

    public static void assertServedContentMatchesSession(String sessionLanguage, String contentLanguage) {
        LanguageIsolation.requireSame(sessionLanguage, contentLanguage, "served_content");
    }
}
