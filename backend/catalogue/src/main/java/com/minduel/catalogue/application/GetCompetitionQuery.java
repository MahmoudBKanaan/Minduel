package com.minduel.catalogue.application;

import java.util.Objects;
import java.util.UUID;

public record GetCompetitionQuery(UUID versionId, Language language) {
    public GetCompetitionQuery {
        Objects.requireNonNull(versionId);
        Objects.requireNonNull(language);
    }

    public enum Language {
        en,
        ar
    }
}
