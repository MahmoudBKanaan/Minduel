package com.minduel.config;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Cardinality and privacy policy for {@code database.pool} (KB NFR-016 / NFR-037 §29).
 *
 * <p>Allowed labels only: {@code active}, {@code idle}, {@code pending}, {@code timeout}. Values are
 * coarse buckets (or yes/no for timeout), never hostnames, SQL, account IDs, vectors, aliases, report
 * notes, tokens or other high-cardinality private values.
 */
public final class DatabasePoolMetrics {
    public static final String METRIC_NAME = "database.pool";

    public static final String LABEL_ACTIVE = "active";
    public static final String LABEL_IDLE = "idle";
    public static final String LABEL_PENDING = "pending";
    public static final String LABEL_TIMEOUT = "timeout";

    public static final Set<String> ALLOWED_LABELS = Set.of(LABEL_ACTIVE, LABEL_IDLE, LABEL_PENDING, LABEL_TIMEOUT);

    public static final String UNKNOWN = "unknown";
    public static final String TIMEOUT_YES = "yes";
    public static final String TIMEOUT_NO = "no";

    private static final Pattern UUID =
            Pattern.compile("(?i)[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    private static final Pattern FORBIDDEN =
            Pattern.compile("(?i).*(token|bearer|authorization|affinity[_-]?vector|raw[_-]?vector|report[_-]?note|"
                    + "moderator[_-]?note|alias\\s*[=:]|account[_-]?id\\s*[=:]|jdbc:|password|hostname).*");

    private DatabasePoolMetrics() {}

    public static boolean isAllowedLabel(String label) {
        return label != null && ALLOWED_LABELS.contains(label);
    }

    /**
     * Connection / waiter count buckets:
     *
     * <ul>
     *   <li>{@code 0}
     *   <li>{@code 1_5}
     *   <li>{@code 6_20}
     *   <li>{@code 21_50}
     *   <li>{@code 50_plus}
     *   <li>{@code unknown}
     * </ul>
     */
    public static String countBucket(Integer count) {
        if (count == null || count < 0) {
            return UNKNOWN;
        }
        int n = count;
        if (n == 0) {
            return "0";
        }
        if (n <= 5) {
            return "1_5";
        }
        if (n <= 20) {
            return "6_20";
        }
        if (n <= 50) {
            return "21_50";
        }
        return "50_plus";
    }

    public static String countBucket(int count) {
        return countBucket(Integer.valueOf(count));
    }

    public static String timeout(boolean timedOut) {
        return timedOut ? TIMEOUT_YES : TIMEOUT_NO;
    }

    public static String timeout(String raw) {
        if (raw == null || raw.isBlank() || isForbiddenLabelValue(raw)) {
            return UNKNOWN;
        }
        String key = raw.trim().toLowerCase(Locale.ROOT);
        if (TIMEOUT_YES.equals(key) || "true".equals(key) || "1".equals(key)) {
            return TIMEOUT_YES;
        }
        if (TIMEOUT_NO.equals(key) || "false".equals(key) || "0".equals(key)) {
            return TIMEOUT_NO;
        }
        return UNKNOWN;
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
        if (TIMEOUT_YES.equals(value)
                || TIMEOUT_NO.equals(value)
                || UNKNOWN.equals(value)
                || value.matches("0|1_5|6_20|21_50|50_plus")) {
            return false;
        }
        if (value.matches("^[0-9]{2,}$")) {
            return true;
        }
        return value.matches("(?i)^[0-9a-f]{16,}$");
    }
}
