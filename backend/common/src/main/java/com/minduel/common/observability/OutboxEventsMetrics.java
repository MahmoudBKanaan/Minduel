package com.minduel.common.observability;

import java.time.Duration;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Cardinality and privacy policy for {@code outbox.events} (KB NFR-016 / NFR-037 §29).
 *
 * <p>Allowed labels only: {@code type}, {@code pending_age}, {@code retry_count}. Account IDs,
 * vectors, aliases, report notes, tokens, payloads and other high-cardinality private values are
 * rejected. Raw retry counters and free-form event type strings are bucketed or allow-listed.
 */
public final class OutboxEventsMetrics {
    public static final String METRIC_NAME = "outbox.events";

    public static final String LABEL_TYPE = "type";
    public static final String LABEL_PENDING_AGE = "pending_age";
    public static final String LABEL_RETRY_COUNT = "retry_count";

    public static final Set<String> ALLOWED_LABELS = Set.of(LABEL_TYPE, LABEL_PENDING_AGE, LABEL_RETRY_COUNT);

    public static final String UNKNOWN = "unknown";

    /** Coarse allow-listed outbox event type categories (not free-form payloads). */
    private static final Set<String> TYPE_CATEGORIES = Set.of(
            "MATCH_FOUND",
            "MATCH_RELEASED",
            "BATTLE_RESULT",
            "BATTLE_TERMINATED",
            "EXPERIENCE_UPDATED",
            "NOTIFICATION",
            "PRIVACY",
            "SAFETY",
            "AUDIT",
            "GENERIC",
            "UNKNOWN");

    private static final Pattern SAFE_TYPE = Pattern.compile("^[A-Z][A-Z0-9_]{0,39}$");
    private static final Pattern UUID =
            Pattern.compile("(?i)[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    private static final Pattern FORBIDDEN =
            Pattern.compile("(?i).*(token|bearer|authorization|affinity[_-]?vector|raw[_-]?vector|report[_-]?note|"
                    + "moderator[_-]?note|alias\\s*[=:]|account[_-]?id\\s*[=:]|password|email|payload).*");

    private OutboxEventsMetrics() {}

    public static boolean isAllowedLabel(String label) {
        return label != null && ALLOWED_LABELS.contains(label);
    }

    /**
     * Maps free-form event types to a low-cardinality category. Unknown but well-formed tokens are
     * collapsed to {@code GENERIC}; sensitive or malformed values become {@code unknown}.
     */
    public static String type(String raw) {
        if (raw == null || raw.isBlank() || isForbiddenLabelValue(raw)) {
            return UNKNOWN;
        }
        String key = raw.trim().toUpperCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
        if (TYPE_CATEGORIES.contains(key)) {
            return key;
        }
        if (key.contains("MATCH")) {
            return key.contains("RELEASE") ? "MATCH_RELEASED" : "MATCH_FOUND";
        }
        if (key.contains("BATTLE") && key.contains("RESULT")) {
            return "BATTLE_RESULT";
        }
        if (key.contains("BATTLE") && key.contains("TERMIN")) {
            return "BATTLE_TERMINATED";
        }
        if (key.contains("EXPERIENCE") || key.contains("PROGRESSION")) {
            return "EXPERIENCE_UPDATED";
        }
        if (key.contains("NOTIF")) {
            return "NOTIFICATION";
        }
        if (key.contains("PRIVACY") || key.contains("EXPORT") || key.contains("DELETION")) {
            return "PRIVACY";
        }
        if (key.contains("SAFETY") || key.contains("REPORT") || key.contains("MODERATION")) {
            return "SAFETY";
        }
        if (key.contains("AUDIT")) {
            return "AUDIT";
        }
        if (SAFE_TYPE.matcher(key).matches() && key.length() <= 40) {
            return "GENERIC";
        }
        return UNKNOWN;
    }

    /**
     * Pending age buckets:
     *
     * <ul>
     *   <li>{@code 0_1s}
     *   <li>{@code 1_10s}
     *   <li>{@code 10_60s}
     *   <li>{@code 1_5m}
     *   <li>{@code 5_15m}
     *   <li>{@code 15m_plus}
     *   <li>{@code unknown}
     * </ul>
     */
    public static String pendingAgeBucket(Duration age) {
        if (age == null || age.isNegative()) {
            return UNKNOWN;
        }
        long seconds = age.getSeconds();
        if (seconds < 1) {
            return "0_1s";
        }
        if (seconds < 10) {
            return "1_10s";
        }
        if (seconds < 60) {
            return "10_60s";
        }
        if (seconds < 300) {
            return "1_5m";
        }
        if (seconds < 900) {
            return "5_15m";
        }
        return "15m_plus";
    }

    public static String pendingAgeBucketMillis(long ageMillis) {
        return pendingAgeBucket(Duration.ofMillis(ageMillis));
    }

    /**
     * Retry count buckets:
     *
     * <ul>
     *   <li>{@code 0}
     *   <li>{@code 1}
     *   <li>{@code 2_3}
     *   <li>{@code 4_7}
     *   <li>{@code 8_plus}
     *   <li>{@code unknown}
     * </ul>
     */
    public static String retryCountBucket(Integer retries) {
        if (retries == null || retries < 0) {
            return UNKNOWN;
        }
        int r = retries;
        if (r == 0) {
            return "0";
        }
        if (r == 1) {
            return "1";
        }
        if (r <= 3) {
            return "2_3";
        }
        if (r <= 7) {
            return "4_7";
        }
        return "8_plus";
    }

    public static String retryCountBucket(int retries) {
        return retryCountBucket(Integer.valueOf(retries));
    }

    public static boolean isForbiddenLabelValue(String value) {
        if (value == null || value.isEmpty()) {
            return true;
        }
        if (value.length() > 64) {
            return true;
        }
        if (value.indexOf('\n') >= 0 || value.indexOf('\r') >= 0) {
            return true;
        }
        if (FORBIDDEN.matcher(value).matches()) {
            return true;
        }
        if (UUID.matcher(value).matches()) {
            return true;
        }
        if (UNKNOWN.equals(value)
                || value.matches("0_1s|1_10s|10_60s|1_5m|5_15m|15m_plus")
                || value.matches("0|1|2_3|4_7|8_plus")
                || TYPE_CATEGORIES.contains(value.toUpperCase(Locale.ROOT))) {
            return false;
        }
        // Raw multi-digit retry / ms values.
        if (value.matches("^[0-9]{2,}$")) {
            return true;
        }
        return value.matches("(?i)^[0-9a-f]{16,}$");
    }
}
