package com.minduel.catalogue.domain;

import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

/** Plain-text participant-facing content for one language-specific question version. */
public record QuestionLocalisation(
        UUID questionVersionId, String wording, String explanation, List<String> tags) {
    private static final Pattern HTML = Pattern.compile("<[^>]+>", Pattern.CASE_INSENSITIVE);

    public QuestionLocalisation {
        Objects.requireNonNull(questionVersionId, "questionVersionId");
        wording = plainText(wording, false, "wording");
        explanation = plainText(explanation, true, "explanation");
        tags = List.copyOf(Objects.requireNonNull(tags, "tags"));
        for (String tag : tags) {
            plainText(tag, false, "tag");
        }
    }

    private static String plainText(String value, boolean nullable, String name) {
        if (value == null && nullable) {
            return null;
        }
        String normalized = Objects.requireNonNull(value, name).trim();
        if (normalized.isEmpty() || HTML.matcher(normalized).find()) {
            throw new IllegalArgumentException(name + " must be nonempty plain text");
        }
        return normalized;
    }
}
