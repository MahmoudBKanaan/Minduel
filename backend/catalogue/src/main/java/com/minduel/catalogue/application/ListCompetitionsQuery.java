package com.minduel.catalogue.application;

import java.util.HashSet;
import java.util.List;

public record ListCompetitionsQuery(
        Language language,
        String cursor,
        int limit,
        String search,
        List<String> categories,
        Difficulty difficulty,
        List<String> warningsExcluded) {
    public ListCompetitionsQuery {
        categories = List.copyOf(categories);
        warningsExcluded = List.copyOf(warningsExcluded);
        if (language == null
                || limit < 1
                || limit > 100
                || (search != null && search.codePointCount(0, search.length()) > 100)
                || categories.size() > 20
                || warningsExcluded.size() > 20
                || new HashSet<>(categories).size() != categories.size()
                || new HashSet<>(warningsExcluded).size() != warningsExcluded.size()) {
            throw new IllegalArgumentException("Competition search is invalid");
        }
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
