package com.minduel.common.validation;

import java.text.Normalizer;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Per-field text canonicalisation (KB §17.3). Policies are field-specific — there is no global
 * normalisation applied to all inputs.
 *
 * <ul>
 *   <li>{@link FieldPolicy#ALIAS} — trim + NFKC + whitespace collapse
 *   <li>{@link FieldPolicy#PROFILE_BIO} — trim + NFKC (no collapse)
 *   <li>{@link FieldPolicy#SEARCH_QUERY} — trim + NFKC
 *   <li>{@link FieldPolicy#REPORT_NOTE} — trim + NFKC
 *   <li>{@link FieldPolicy#NONE} — identity (identifiers, enums, scores, …)
 * </ul>
 */
public final class CanonicalText {
    private static final Pattern MULTI_WHITESPACE = Pattern.compile("\\s+");

    private CanonicalText() {}

    /**
     * Field-level normalisation policy. Callers must select the policy for the specific input; do
     * not normalise all request strings with a single shared rule.
     */
    public enum FieldPolicy {
        /** Alias: Trim + NFKC + whitespace collapse. */
        ALIAS,
        /** Profile bio: Trim + NFKC only. */
        PROFILE_BIO,
        /** Search query: Trim + NFKC only. */
        SEARCH_QUERY,
        /** Report note: Trim + NFKC only. */
        REPORT_NOTE,
        /** No normalisation (language enums, UUIDs, scores, push tokens, …). */
        NONE
    }

    /**
     * Applies the field-specific policy. {@code null} remains {@code null}. Does not validate
     * grapheme limits or content allow-lists — pair with {@link GraphemeCounter} / domain rules.
     */
    public static String apply(FieldPolicy policy, String raw) {
        Objects.requireNonNull(policy, "policy");
        if (raw == null) {
            return null;
        }
        return switch (policy) {
            case NONE -> raw;
            case ALIAS -> collapseWhitespace(nfkc(trim(raw)));
            case PROFILE_BIO, SEARCH_QUERY, REPORT_NOTE -> nfkc(trim(raw));
        };
    }

    /** Convenience: alias policy. */
    public static String alias(String raw) {
        return apply(FieldPolicy.ALIAS, raw);
    }

    /** Convenience: profile bio policy. */
    public static String profileBio(String raw) {
        return apply(FieldPolicy.PROFILE_BIO, raw);
    }

    /** Convenience: search query policy. */
    public static String searchQuery(String raw) {
        return apply(FieldPolicy.SEARCH_QUERY, raw);
    }

    /** Convenience: report note policy. */
    public static String reportNote(String raw) {
        return apply(FieldPolicy.REPORT_NOTE, raw);
    }

    /** Leading/trailing Unicode whitespace only (does not collapse internal runs). */
    public static String trim(String value) {
        Objects.requireNonNull(value, "value");
        return value.strip();
    }

    /** Unicode NFKC normalisation. */
    public static String nfkc(String value) {
        Objects.requireNonNull(value, "value");
        return Normalizer.normalize(value, Normalizer.Form.NFKC);
    }

    /**
     * Collapses each internal run of whitespace to a single ASCII space, then trims. Used only for
     * alias (not bio/search/report-note).
     */
    public static String collapseWhitespace(String value) {
        Objects.requireNonNull(value, "value");
        return MULTI_WHITESPACE.matcher(value.strip()).replaceAll(" ");
    }
}
