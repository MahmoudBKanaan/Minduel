package com.minduel.profile.infrastructure.validation;

import com.minduel.common.validation.CanonicalText;
import com.minduel.common.validation.GraphemeCounter;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Optional profile free-text validation (KB VAL profile bio). Enforces 0–300 grapheme clusters, no
 * URLs/contact details in Version 1, and safe Unicode (NFKC + no control/bidi).
 */
public final class ProfileTextValidator {
    public static final int MIN_GRAPHEMES = 0;
    public static final int MAX_GRAPHEMES = 300;

    private static final Pattern URL = Pattern.compile("(?i)(https?://|www\\.|\\.[a-z]{2,}(/|\\s|$))");
    private static final Pattern EMAIL = Pattern.compile("(?i)[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}");
    private static final Pattern PHONE = Pattern.compile("(?i)(\\+\\d{6,}|\\b\\d{3}[-.\\s]?\\d{3}[-.\\s]?\\d{4}\\b)");
    private static final Pattern HANDLE = Pattern.compile("(?i)(^|\\s)@[A-Za-z0-9_]{2,}");

    private ProfileTextValidator() {}

    /**
     * Validates profile bio / self-description. Empty/blank becomes empty string after trim policy.
     * Returns NFKC-normalised text.
     */
    public static String requireValidBio(String raw) {
        Objects.requireNonNull(raw, "bio");
        String normalised = CanonicalText.profileBio(raw);
        if (normalised == null) {
            throw new IllegalArgumentException("bio must not be null");
        }
        GraphemeCounter.requireWithin(normalised, MIN_GRAPHEMES, MAX_GRAPHEMES);
        rejectContactAndUrls(normalised, "bio");
        return normalised;
    }

    public static boolean isValidBio(String raw) {
        try {
            requireValidBio(raw);
            return true;
        } catch (RuntimeException ex) {
            return false;
        }
    }

    /** Optional field: null stays null; non-null must pass bio rules. */
    public static String requireValidOptionalBio(String raw) {
        if (raw == null) {
            return null;
        }
        String normalised = requireValidBio(raw);
        return normalised.isEmpty() ? "" : normalised;
    }

    private static void rejectContactAndUrls(String text, String field) {
        if (URL.matcher(text).find()) {
            throw new IllegalArgumentException(field + " must not contain URLs in Version 1");
        }
        if (EMAIL.matcher(text).find()
                || PHONE.matcher(text).find()
                || HANDLE.matcher(text).find()) {
            throw new IllegalArgumentException(field + " must not contain contact details in Version 1");
        }
    }
}
