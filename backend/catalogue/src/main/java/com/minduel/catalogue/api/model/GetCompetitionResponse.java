package com.minduel.catalogue.api.model;

import jakarta.annotation.Generated;
import java.util.List;
import java.util.UUID;

@Generated("minduel-openapi-contract")
public record GetCompetitionResponse(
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
    public GetCompetitionResponse {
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
