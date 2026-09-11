package com.minduel.common.language;

import java.util.Objects;
import java.util.UUID;

/**
 * Value carrier for an immutable language code on a domain aggregate (ticket 2326).
 * Language is fixed at creation and must never be mutated in place.
 */
public record LanguageBoundRecord(LanguageBoundEntityType entityType, UUID entityId, LanguageCode language) {
    public LanguageBoundRecord {
        Objects.requireNonNull(entityType, "entityType");
        Objects.requireNonNull(entityId, "entityId");
        Objects.requireNonNull(language, "language");
    }

    public static LanguageBoundRecord of(LanguageBoundEntityType type, UUID id, String language) {
        return new LanguageBoundRecord(type, id, LanguageCode.parseExplicit(language));
    }

    /** Rejects attempts to "change" language — create a new version/entity instead. */
    public LanguageBoundRecord withLanguage(LanguageCode next) {
        Objects.requireNonNull(next, "next");
        if (!language.sameAs(next)) {
            throw new IllegalStateException(entityType.tableOrAggregate() + " language is immutable after creation");
        }
        return this;
    }
}
