package com.minduel.profile.domain;

import com.minduel.profile.infrastructure.validation.AliasValidator;
import java.util.Locale;
import java.util.Objects;

/**
 * Public pseudonymous display name (KB FR-004 / VAL alias). Construct only through {@link
 * Validator}; stores display and canonical forms; enforces 3–30 grapheme clusters and AliasValidator
 * content rules.
 */
public final class Alias {
    public static final int MIN_GRAPHEMES = AliasValidator.MIN_GRAPHEMES;
    public static final int MAX_GRAPHEMES = AliasValidator.MAX_GRAPHEMES;

    private final String display;
    private final String canonical;
    private final int graphemeCount;

    private Alias(String display, String canonical, int graphemeCount) {
        this.display = display;
        this.canonical = canonical;
        this.graphemeCount = graphemeCount;
    }

    /** Preferred factory — always runs {@link Validator}. */
    public static Alias of(String raw) {
        return Validator.validate(raw);
    }

    public String display() {
        return display;
    }

    public String canonical() {
        return canonical;
    }

    public int graphemeCount() {
        return graphemeCount;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Alias other)) {
            return false;
        }
        return canonical.equals(other.canonical);
    }

    @Override
    public int hashCode() {
        return canonical.hashCode();
    }

    @Override
    public String toString() {
        return display;
    }

    /** Sole construction path for aliases — delegates to {@link AliasValidator}. */
    public static final class Validator {
        private Validator() {}

        public static Alias validate(String raw) {
            Objects.requireNonNull(raw, "alias");
            String display = AliasValidator.requireValid(raw);
            int graphemes = com.minduel.common.validation.GraphemeCounter.count(display);
            String canonical = display.toLowerCase(Locale.ROOT);
            return new Alias(display, canonical, graphemes);
        }

        public static boolean isValid(String raw) {
            return AliasValidator.isValid(raw);
        }
    }
}
