package com.minduel.consent.application;

import java.util.Locale;
import java.util.Objects;

public record ListPoliciesQuery(Language language) {
    public ListPoliciesQuery {
        Objects.requireNonNull(language, "language");
    }

    public enum Language {
        en,
        ar;

        public Locale locale() {
            return Locale.forLanguageTag(name());
        }
    }
}
