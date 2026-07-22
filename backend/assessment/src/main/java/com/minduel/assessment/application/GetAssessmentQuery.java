package com.minduel.assessment.application;

import java.util.Objects;

public record GetAssessmentQuery(Language language) {
    public GetAssessmentQuery {
        Objects.requireNonNull(language, "language");
    }

    public enum Language {
        en,
        ar
    }
}
