package com.minduel.catalogue.api.model;

import jakarta.annotation.Generated;
import java.util.List;

@Generated("minduel-openapi-contract")
public record ListCompetitionsRequest(
        Language language,
        String cursor,
        Integer limit,
        String search,
        List<String> categories,
        Difficulty difficulty,
        List<String> warningsExcluded) {
    public ListCompetitionsRequest {
        categories = categories == null ? List.of() : List.copyOf(categories);
        warningsExcluded = warningsExcluded == null ? List.of() : List.copyOf(warningsExcluded);
    }

    public enum Language {
        en,
        ar
    }

    public enum Difficulty {
        BEGINNER,
        INTERMEDIATE,
        ADVANCED
    }
}
