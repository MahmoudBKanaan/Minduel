package com.minduel.assessment.domain;

import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

/** Human-authored bilingual wording for a versioned assessment item. */
public record AssessmentItemLocalisation(
        UUID id,
        UUID assessmentItemId,
        String language,
        String wording,
        String optionA,
        String optionB,
        String wordingHash,
        UUID reviewedBy) {
    private static final Pattern SHA_256 = Pattern.compile("[0-9a-f]{64}");

    public AssessmentItemLocalisation {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(assessmentItemId, "assessmentItemId");
        language = Objects.requireNonNull(language, "language").trim();
        if (!language.equals("en") && !language.equals("ar")) {
            throw new IllegalArgumentException("language must be en or ar");
        }
        wording = requiredText(wording, "wording");
        optionA = requiredText(optionA, "optionA");
        optionB = requiredText(optionB, "optionB");
        wordingHash = Objects.requireNonNull(wordingHash, "wordingHash");
        if (!SHA_256.matcher(wordingHash).matches()) {
            throw new IllegalArgumentException("wordingHash must be lowercase SHA-256");
        }
    }

    private static String requiredText(String value, String name) {
        String text = Objects.requireNonNull(value, name).trim();
        if (text.isEmpty()) {
            throw new IllegalArgumentException(name + " must not be blank");
        }
        return text;
    }
}
