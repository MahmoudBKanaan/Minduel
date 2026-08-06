package com.minduel.privacy.observability;

import java.time.Duration;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Cardinality and privacy policy for {@code privacy.requests} (KB NFR-016 / NFR-037 §29 / FR-050 /
 * FR-051).
 *
 * <p>Allowed labels only: {@code type}, {@code status}, {@code age_bucket}. Account IDs, vectors,
 * aliases, report notes, tokens, export object keys and other high-cardinality private values are
 * rejected.
 */
public final class PrivacyRequestsMetrics {
    public static final String METRIC_NAME = "privacy.requests";

    public static final String LABEL_TYPE = "type";
    public static final String LABEL_STATUS = "status";
    public static final String LABEL_AGE_BUCKET = "age_bucket";

    public static final Set<String> ALLOWED_LABELS = Set.of(LABEL_TYPE, LABEL_STATUS, LABEL_AGE_BUCKET);

    public static final String UNKNOWN = "unknown";

    private static final Set<String> TYPES = Set.of("EXPORT", "DELETION", "UNKNOWN");
    private static final Set<String> STATUSES = Set.of(
            "REQUESTED", "RESTRICTED", "PROCESSING", "READY", "COMPLETED", "FAILED", "EXPIRED", "RECOVERED", "UNKNOWN");

    private static final Pattern UUID =
            Pattern.compile("(?i)[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    private static final Pattern FORBIDDEN =
            Pattern.compile("(?i).*(token|bearer|authorization|affinity[_-]?vector|raw[_-]?vector|report[_-]?note|"
                    + "moderator[_-]?note|alias\\s*[=:]|account[_-]?id\\s*[=:]|user[_-]?id\\s*[=:]|"
                    + "export[_-]?object|object[_-]?key).*");

    private PrivacyRequestsMetrics() {}

    public static boolean isAllowedLabel(String label) {
        return label != null && ALLOWED_LABELS.contains(label);
    }

    public static String type(String raw) {
        if (raw == null || raw.isBlank() || isForbiddenLabelValue(raw)) {
            return UNKNOWN;
        }
        String key = raw.trim().toUpperCase(Locale.ROOT);
        return TYPES.contains(key) ? key : UNKNOWN;
    }

    public static String status(String raw) {
        if (raw == null || raw.isBlank() || isForbiddenLabelValue(raw)) {
            return UNKNOWN;
        }
        String key = raw.trim().toUpperCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
        return STATUSES.contains(key) ? key : UNKNOWN;
    }

    /**
     * Age since request:
     *
     * <ul>
     *   <li>{@code 0_1h}
     *   <li>{@code 1_24h}
     *   <li>{@code 1_7d}
     *   <li>{@code 7_30d}
     *   <li>{@code 30d_plus}
     *   <li>{@code unknown}
     * </ul>
     */
    public static String ageBucket(Duration age) {
        if (age == null || age.isNegative()) {
            return UNKNOWN;
        }
        long hours = age.toHours();
        if (hours < 1) {
            return "0_1h";
        }
        if (hours < 24) {
            return "1_24h";
        }
        long days = age.toDays();
        if (days < 7) {
            return "1_7d";
        }
        if (days < 30) {
            return "7_30d";
        }
        return "30d_plus";
    }

    public static String ageBucketMillis(long ageMillis) {
        return ageBucket(Duration.ofMillis(ageMillis));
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
                || value.matches("0_1h|1_24h|1_7d|7_30d|30d_plus")
                || TYPES.contains(value.toUpperCase(Locale.ROOT))
                || STATUSES.contains(value.toUpperCase(Locale.ROOT))) {
            return false;
        }
        return value.matches("(?i)^[0-9a-f]{16,}$") || value.matches("^[0-9]{6,}$");
    }
}
