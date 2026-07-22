package com.minduel.common.validation;

import com.ibm.icu.text.BreakIterator;
import java.util.Locale;
import java.util.Objects;

/**
 * Counts Unicode extended grapheme clusters using ICU4J (KB VAL field limits for alias, bio, search,
 * report notes). Rejects invalid control characters and bidirectional formatting controls that can
 * spoof UI direction.
 */
public final class GraphemeCounter {
    private GraphemeCounter() {}

    /**
     * Returns the number of grapheme clusters in {@code value}.
     *
     * @throws IllegalArgumentException if the text contains disallowed control or bidi characters
     */
    public static int count(String value) {
        Objects.requireNonNull(value, "value");
        rejectInvalidCharacters(value);
        BreakIterator iterator = BreakIterator.getCharacterInstance(Locale.ROOT);
        iterator.setText(value);
        int count = 0;
        iterator.first();
        while (iterator.next() != BreakIterator.DONE) {
            count++;
        }
        return count;
    }

    /**
     * Validates and counts; returns the count when {@code min <= count <= max}.
     *
     * @throws IllegalArgumentException on invalid characters or out-of-range length
     */
    public static int requireWithin(String value, int minInclusive, int maxInclusive) {
        if (minInclusive < 0 || maxInclusive < minInclusive) {
            throw new IllegalArgumentException("invalid min/max bounds");
        }
        int count = count(value);
        if (count < minInclusive || count > maxInclusive) {
            throw new IllegalArgumentException(
                    "grapheme count " + count + " outside [" + minInclusive + "," + maxInclusive + "]");
        }
        return count;
    }

    /** True when the string contains no disallowed control/bidi characters. */
    public static boolean isSafeText(String value) {
        if (value == null) {
            return false;
        }
        try {
            rejectInvalidCharacters(value);
            return true;
        } catch (RuntimeException ex) {
            return false;
        }
    }

    static void rejectInvalidCharacters(String value) {
        final int length = value.length();
        for (int i = 0; i < length; ) {
            int cp = value.codePointAt(i);
            i += Character.charCount(cp);
            if (isDisallowed(cp)) {
                throw new IllegalArgumentException(
                        String.format(Locale.ROOT, "disallowed code point U+%04X", cp));
            }
        }
    }

    /**
     * Disallows C0/C1 controls (except TAB/LF/CR which are still rejected for free-text fields per
     * KB no-control policy), DEL, and Unicode bidi formatting controls.
     */
    public static boolean isDisallowed(int codePoint) {
        if (codePoint == '\t' || codePoint == '\n' || codePoint == '\r') {
            return true; // KB: no control chars in user text fields
        }
        if (codePoint < 0x20 || (codePoint >= 0x7F && codePoint <= 0x9F)) {
            return true;
        }
        // Explicit bidi controls (KB alias / profile rules).
        return switch (codePoint) {
            case 0x061C, // Arabic Letter Mark
                    0x200E, // LRM
                    0x200F, // RLM
                    0x202A, // LRE
                    0x202B, // RLE
                    0x202C, // PDF
                    0x202D, // LRO
                    0x202E, // RLO
                    0x2066, // LRI
                    0x2067, // RLI
                    0x2068, // FSI
                    0x2069 // PDI
                    -> true;
            default -> false;
        };
    }
}
