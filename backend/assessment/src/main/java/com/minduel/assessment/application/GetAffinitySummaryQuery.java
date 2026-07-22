package com.minduel.assessment.application;

import java.util.Objects;

public record GetAffinitySummaryQuery(Language language) {
    public GetAffinitySummaryQuery {
        Objects.requireNonNull(language, "language");
    }

    public enum Language {
        en,
        ar
    }
}
