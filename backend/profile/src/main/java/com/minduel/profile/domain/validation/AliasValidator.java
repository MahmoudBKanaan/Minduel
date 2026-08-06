package com.minduel.profile.domain.validation;

import com.minduel.common.validation.CanonicalText;
import com.minduel.common.validation.GraphemeCounter;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Alias validation (KB FR-004 / VAL alias / Unicode safety). Rejects contact details, URLs, social
 * handles, prohibited terms, control/bidi characters and unsafe mixed-script impersonation.
 */
public final class AliasValidator {
    public static final int MIN_GRAPHEMES = 3;
    public static final int MAX_GRAPHEMES = 30;

    private static final Pattern URL = Pattern.compile("(?i)(https?://|www\\.|\\.[a-z]{2,}(/|\\s|$))");
    private static final Pattern EMAIL = Pattern.compile("(?i)[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}");
    private static final Pattern PHONE = Pattern.compile("(?i)(\\+\\d{6,}|\\b\\d{3}[-.\\s]?\\d{3}[-.\\s]?\\d{4}\\b)");
    private static final Pattern HANDLE =
            Pattern.compile("(?i)(^|\\s)(@[A-Za-z0-9_]{2,}|t\\.me/|telegram\\.|discord\\.gg/|ig:|insta:)");
    private static final Pattern WHATSAPP_OR_TG = Pattern.compile("(?i)(whatsapp|telegram|signal\\s*me)");

    /** Whole-alias reserved names (case-insensitive, letters/digits only). */
    private static final Set<String> PROHIBITED_EXACT =
            Set.of("admin", "moderator", "minduel", "official", "support", "staff", "system", "null", "undefined");

    /** Token-level reserved words (must not appear as a standalone word). */
    private static final Set<String> PROHIBITED_TOKENS =
            Set.of("admin", "moderator", "official", "support", "staff", "system");

    private AliasValidator() {}

    /**
     * Validates and returns the display form (NFKC, collapsed whitespace). Throws {@link
     * IllegalArgumentException} with a safe, non-localised message on failure.
     */
    public static String requireValid(String raw) {
        Objects.requireNonNull(raw, "alias");
        if (!GraphemeCounter.isSafeText(raw)) {
            throw new IllegalArgumentException("alias contains unsafe control characters");
        }
        String display = CanonicalText.alias(raw);
        if (display == null || display.isBlank()) {
            throw new IllegalArgumentException("alias must not be blank");
        }
        GraphemeCounter.requireWithin(display, MIN_GRAPHEMES, MAX_GRAPHEMES);
        // GraphemeCounter already rejects control/bidi characters.
        rejectContactUrlHandle(display);
        rejectProhibitedTerms(display);
        rejectUnsafeMixedScript(display);
        return display;
    }

    public static boolean isValid(String raw) {
        try {
            requireValid(raw);
            return true;
        } catch (RuntimeException ex) {
            return false;
        }
    }

    public static String toCanonical(String displayOrRaw) {
        String display = requireValid(displayOrRaw);
        return display.toLowerCase(Locale.ROOT);
    }

    private static void rejectContactUrlHandle(String display) {
        if (URL.matcher(display).find()) {
            throw new IllegalArgumentException("alias must not contain URLs");
        }
        if (EMAIL.matcher(display).find()) {
            throw new IllegalArgumentException("alias must not contain contact details");
        }
        if (PHONE.matcher(display).find()) {
            throw new IllegalArgumentException("alias must not contain contact details");
        }
        if (HANDLE.matcher(display).find() || display.indexOf('@') >= 0) {
            throw new IllegalArgumentException("alias must not contain handles");
        }
        if (WHATSAPP_OR_TG.matcher(display).find()) {
            throw new IllegalArgumentException("alias must not contain contact details");
        }
    }

    private static void rejectProhibitedTerms(String display) {
        String folded = display.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", "");
        if (PROHIBITED_EXACT.contains(folded)) {
            throw new IllegalArgumentException("alias contains a prohibited term");
        }
        for (String token : display.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+")) {
            if (!token.isEmpty() && PROHIBITED_TOKENS.contains(token)) {
                throw new IllegalArgumentException("alias contains a prohibited term");
            }
        }
    }

    /**
     * Rejects confusable mixed-script impersonation: Latin letters combined with Cyrillic (or Greek)
     * lookalikes in the same token without spaces, a common spoofing pattern.
     */
    private static void rejectUnsafeMixedScript(String display) {
        boolean hasLatin = false;
        boolean hasCyrillic = false;
        boolean hasGreek = false;
        boolean hasArabic = false;
        boolean hasHan = false;
        for (int i = 0; i < display.length(); ) {
            int cp = display.codePointAt(i);
            i += Character.charCount(cp);
            if (Character.isWhitespace(cp) || !Character.isLetter(cp)) {
                continue;
            }
            Character.UnicodeScript script = Character.UnicodeScript.of(cp);
            switch (script) {
                case LATIN -> hasLatin = true;
                case CYRILLIC -> hasCyrillic = true;
                case GREEK -> hasGreek = true;
                case ARABIC -> hasArabic = true;
                case HAN, HIRAGANA, KATAKANA -> hasHan = true;
                default -> {
                    // Other scripts allowed alone; combinations checked below.
                }
            }
        }
        int scriptFamilies = 0;
        if (hasLatin) {
            scriptFamilies++;
        }
        if (hasCyrillic) {
            scriptFamilies++;
        }
        if (hasGreek) {
            scriptFamilies++;
        }
        if (hasArabic) {
            scriptFamilies++;
        }
        if (hasHan) {
            scriptFamilies++;
        }
        // Latin+Cyrillic or Latin+Greek in one alias is a classic impersonation vector.
        if (hasLatin && (hasCyrillic || hasGreek)) {
            throw new IllegalArgumentException("alias must not mix Latin with confusable scripts");
        }
        if (scriptFamilies > 2) {
            throw new IllegalArgumentException("alias uses unsafe mixed scripts");
        }
    }
}
