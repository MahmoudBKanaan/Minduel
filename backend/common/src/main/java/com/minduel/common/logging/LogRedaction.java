package com.minduel.common.logging;

import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Redacts sensitive material from log strings (NFR-016 / privacy minimisation): bearer and refresh
 * tokens, emails, affinity vectors, assessment answers, report notes, push tokens, E2EE material and
 * provider assertions.
 */
public final class LogRedaction {
    public static final String REDACTED = "[REDACTED]";

    private static final Pattern BEARER = Pattern.compile("(?i)(bearer\\s+)[A-Za-z0-9\\-._~+/]+=*");
    private static final Pattern REFRESH_TOKEN =
            Pattern.compile("(?i)(refresh[_-]?token\\s*[=:]\\s*)(\"[^\"]+\"|'[^']+'|\\S+)");
    private static final Pattern ACCESS_TOKEN =
            Pattern.compile("(?i)(access[_-]?token\\s*[=:]\\s*)(\"[^\"]+\"|'[^']+'|\\S+)");
    private static final Pattern EMAIL = Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");
    private static final Pattern VECTOR = Pattern.compile(
            "(?i)((?:affinity[_-]?vector|raw[_-]?vector|vector)\\s*[=:]\\s*)(\\[[^\\]]*\\]|\\{[^}]*\\}|\\S+)");
    private static final Pattern ASSESSMENT_ANSWER = Pattern.compile(
            "(?i)((?:assessment[_-]?answer|answer[_-]?value|binary[_-]?answer)\\s*[=:]\\s*)(\"[^\"]+\"|'[^']+'|\\S+)");
    private static final Pattern REPORT_NOTE = Pattern.compile(
            "(?i)((?:report[_-]?note|reportNote|moderator[_-]?note)\\s*[=:]\\s*)(\"[^\"]+\"|'[^']+'|.+)");
    private static final Pattern PUSH_TOKEN = Pattern.compile(
            "(?i)((?:push[_-]?token|fcm[_-]?token|device[_-]?token)\\s*[=:]\\s*)(\"[^\"]+\"|'[^']+'|\\S+)");
    private static final Pattern E2EE = Pattern.compile(
            "(?i)((?:e2ee[_-]?(?:key|material|secret)|private[_-]?key|session[_-]?key|megolm|olm)\\s*[=:]\\s*)(\"[^\"]+\"|'[^']+'|\\S+)");
    private static final Pattern PROVIDER_ASSERTION = Pattern.compile(
            "(?i)((?:id[_-]?token|provider[_-]?assertion|jwt|saml[_-]?assertion)\\s*[=:]\\s*)(\"[^\"]+\"|'[^']+'|\\S+)");
    private static final Pattern AUTHORIZATION_HEADER =
            Pattern.compile("(?i)(authorization\\s*[=:]\\s*)(\"[^\"]+\"|'[^']+'|\\S+)");
    private static final Pattern PASSWORD =
            Pattern.compile("(?i)((?:password|passwd|secret)\\s*[=:]\\s*)(\"[^\"]+\"|'[^']+'|\\S+)");
    private static final Pattern JSON_RESTRICTED_VALUE = Pattern.compile(
            "(?i)(\"(?:authorization|access[_-]?token|refresh[_-]?token|push[_-]?token|fcm[_-]?token|device[_-]?token|password|passwd|secret|affinity[_-]?vector|raw[_-]?vector|assessment[_-]?answer|answer[_-]?value|binary[_-]?answer|report[_-]?note|moderator[_-]?note|e2ee[_-]?(?:key|material|secret)|private[_-]?key|session[_-]?key|id[_-]?token|provider[_-]?assertion|jwt|saml[_-]?assertion|private[_-]?profile|profile[_-]?alias|alias|bio|country[_-]?band|education[_-]?band)\"\\s*:\\s*)(\"(?:\\\\.|[^\"\\\\])*\"|\\[[^\\]]*\\]|\\{[^}]*\\}|[^,}\\s]+)");
    private static final Pattern PRIVATE_PROFILE = Pattern.compile(
            "(?i)((?:private[_-]?profile|profile[_-]?alias|alias|bio|country[_-]?band|education[_-]?band)\\s*[=:]\\s*)(\"[^\"]+\"|'[^']+'|\\S+)");

    private LogRedaction() {}

    /** Returns a redacted copy of {@code input}; {@code null} stays {@code null}. */
    public static String redact(String input) {
        if (input == null) {
            return null;
        }
        if (input.isEmpty()) {
            return input;
        }
        // Escape control characters first so logs cannot smuggle newlines/ANSI into adjacent lines.
        String value = escapeControlCharacters(input);
        value = BEARER.matcher(value).replaceAll("$1" + REDACTED);
        value = AUTHORIZATION_HEADER.matcher(value).replaceAll("$1" + REDACTED);
        value = REFRESH_TOKEN.matcher(value).replaceAll("$1" + REDACTED);
        value = ACCESS_TOKEN.matcher(value).replaceAll("$1" + REDACTED);
        value = PUSH_TOKEN.matcher(value).replaceAll("$1" + REDACTED);
        value = E2EE.matcher(value).replaceAll("$1" + REDACTED);
        value = PROVIDER_ASSERTION.matcher(value).replaceAll("$1" + REDACTED);
        value = ASSESSMENT_ANSWER.matcher(value).replaceAll("$1" + REDACTED);
        value = REPORT_NOTE.matcher(value).replaceAll("$1" + REDACTED);
        value = VECTOR.matcher(value).replaceAll("$1" + REDACTED);
        value = PRIVATE_PROFILE.matcher(value).replaceAll("$1" + REDACTED);
        value = PASSWORD.matcher(value).replaceAll("$1" + REDACTED);
        value = JSON_RESTRICTED_VALUE.matcher(value).replaceAll("$1\"" + REDACTED + "\"");
        value = EMAIL.matcher(value).replaceAll(REDACTED);
        return value;
    }

    /**
     * Escapes C0/C1 control characters (except tab) so log injection via CR/LF/ESC is visible and
     * non-executable in common log sinks.
     */
    public static String escapeControlCharacters(String input) {
        Objects.requireNonNull(input, "input");
        StringBuilder sb = new StringBuilder(input.length());
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            if (c == '\t') {
                sb.append(c);
            } else if (c < 0x20 || c == 0x7F || (c >= 0x80 && c <= 0x9F)) {
                sb.append(String.format(Locale.ROOT, "\\u%04x", (int) c));
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    /** Redacts each argument that is a {@link CharSequence} or {@link Object#toString()} value. */
    public static Object[] redactArgs(Object... args) {
        if (args == null) {
            return null;
        }
        Object[] copy = new Object[args.length];
        for (int i = 0; i < args.length; i++) {
            Object arg = args[i];
            if (arg == null) {
                copy[i] = null;
            } else if (arg instanceof CharSequence cs) {
                copy[i] = redact(cs.toString());
            } else {
                copy[i] = redact(String.valueOf(arg));
            }
        }
        return copy;
    }

    /** True when the string still appears to contain an unredacted email or bearer token. */
    public static boolean mayContainSensitiveMaterial(String input) {
        if (input == null || input.isBlank()) {
            return false;
        }
        String lower = input.toLowerCase(Locale.ROOT);
        if (lower.contains(REDACTED.toLowerCase(Locale.ROOT))
                && !EMAIL.matcher(input).find()) {
            // Still check bearer without redaction marker on the secret part.
        }
        return EMAIL.matcher(input).find()
                || BEARER.matcher(input).find()
                || lower.contains("refresh_token=")
                || lower.contains("push_token=")
                || lower.contains("e2ee");
    }

    public static String requireNonSensitive(String input) {
        Objects.requireNonNull(input, "input");
        String redacted = redact(input);
        if (mayContainSensitiveMaterial(redacted)) {
            return REDACTED;
        }
        return redacted;
    }
}
