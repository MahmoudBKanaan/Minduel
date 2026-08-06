package com.minduel.catalogue.application;

import java.util.List;
import java.util.UUID;

public record GetCompetitionResult(
        UUID id,
        UUID conceptualId,
        int version,
        String title,
        String description,
        List<String> examples,
        Difficulty difficulty,
        int duration,
        List<String> warnings,
        ActivityBucket activityBucket,
        boolean joinable) {
    public GetCompetitionResult {
        examples = List.copyOf(examples);
        warnings = List.copyOf(warnings);
    }

    public enum Difficulty {
        BEGINNER,
        INTERMEDIATE,
        ADVANCED
    }

    public enum ActivityBucket {
        QUIET,
        MODERATE,
        ACTIVE
    }
}
