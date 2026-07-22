package com.minduel.catalogue.infrastructure.search;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** Projection row from parameterised competition catalogue search. */
public record CompetitionSearchHit(
        UUID competitionVersionId,
        UUID competitionId,
        String language,
        String difficulty,
        String safetyClass,
        Instant activatedAt,
        String title,
        String description,
        List<String> warnings,
        double rank) {
    public CompetitionSearchHit {
        Objects.requireNonNull(competitionVersionId, "competitionVersionId");
        Objects.requireNonNull(competitionId, "competitionId");
        Objects.requireNonNull(language, "language");
        Objects.requireNonNull(difficulty, "difficulty");
        Objects.requireNonNull(safetyClass, "safetyClass");
        Objects.requireNonNull(title, "title");
        Objects.requireNonNull(description, "description");
        warnings = List.copyOf(Objects.requireNonNull(warnings, "warnings"));
    }
}
