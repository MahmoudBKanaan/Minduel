package com.minduel.catalogue.domain;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** Participant-facing content for one language-specific competition version. */
public record CompetitionLocalisation(
        UUID competitionVersionId, String title, String description, List<String> examples, List<String> warnings) {
    public CompetitionLocalisation {
        Objects.requireNonNull(competitionVersionId, "competitionVersionId");
        title = required(title, 200, "title");
        description = required(description, 5000, "description");
        examples = copyList(examples, 10, 500, "examples");
        warnings = copyList(warnings, 20, 500, "warnings");
    }

    @Override
    public List<String> examples() {
        return List.copyOf(examples);
    }

    @Override
    public List<String> warnings() {
        return List.copyOf(warnings);
    }

    private static String required(String value, int maximumLength, String name) {
        String normalized = Objects.requireNonNull(value, name).trim();
        if (normalized.isEmpty() || normalized.length() > maximumLength) {
            throw new IllegalArgumentException(name + " has an invalid length");
        }
        return normalized;
    }

    private static List<String> copyList(List<String> source, int maximumItems, int maximumLength, String name) {
        Objects.requireNonNull(source, name);
        if (source.size() > maximumItems) {
            throw new IllegalArgumentException(name + " has too many items");
        }
        List<String> copy = source.stream()
                .map(value -> required(value, maximumLength, name + " item"))
                .toList();
        return List.copyOf(copy);
    }
}
