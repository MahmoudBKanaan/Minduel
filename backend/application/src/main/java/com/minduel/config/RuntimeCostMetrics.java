package com.minduel.config;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Cardinality and privacy policy for {@code runtime.cost} (KB NFR-016 / NFR-037 §29 / business-cost
 * dashboard).
 *
 * <p>Allowed labels only: {@code service_category} and {@code cost_bucket}. Account IDs, vectors,
 * aliases, report notes, tokens and other high-cardinality private values are rejected. Raw currency
 * amounts are never used as labels.
 */
public final class RuntimeCostMetrics {
    public static final String METRIC_NAME = "runtime.cost";

    public static final String LABEL_SERVICE_CATEGORY = "service_category";
    public static final String LABEL_COST_BUCKET = "cost_bucket";

    public static final Set<String> ALLOWED_LABELS = Set.of(LABEL_SERVICE_CATEGORY, LABEL_COST_BUCKET);

    public static final String UNKNOWN = "unknown";

    private static final Set<String> SERVICE_CATEGORIES = Set.of(
            "API",
            "DATABASE",
            "REDIS",
            "MEDIA",
            "TURN",
            "NOTIFICATION",
            "OBSERVABILITY",
            "MODERATION",
            "SUPPORT",
            "EGRESS",
            "COMPUTE",
            "STORAGE",
            "OTHER",
            "UNKNOWN");

    private static final Pattern UUID =
            Pattern.compile("(?i)[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    private static final Pattern FORBIDDEN =
            Pattern.compile("(?i).*(token|bearer|authorization|affinity[_-]?vector|raw[_-]?vector|report[_-]?note|"
                    + "moderator[_-]?note|alias\\s*[=:]|account[_-]?id\\s*[=:]|invoice|card|iban).*");

    private RuntimeCostMetrics() {}

    public static boolean isAllowedLabel(String label) {
        return label != null && ALLOWED_LABELS.contains(label);
    }

    public static String serviceCategory(String raw) {
        if (raw == null || raw.isBlank() || isForbiddenLabelValue(raw)) {
            return UNKNOWN;
        }
        String key = raw.trim()
                .toUpperCase(Locale.ROOT)
                .replace('-', '_')
                .replace(' ', '_')
                .replace('/', '_');
        if (SERVICE_CATEGORIES.contains(key)) {
            return key;
        }
        // Map common aliases.
        return switch (key) {
            case "APP", "APPLICATION", "HTTP", "REST", "WEBSOCKET" -> "API";
            case "POSTGRES", "POSTGRESQL", "SQL", "DB" -> "DATABASE";
            case "CACHE", "KV" -> "REDIS";
            case "LIVEKIT", "WEBRTC", "AUDIO" -> "MEDIA";
            case "RELAY", "ICE" -> "TURN";
            case "PUSH", "FCM", "APNS", "EMAIL" -> "NOTIFICATION";
            case "METRICS", "LOGS", "TRACES", "OTEL" -> "OBSERVABILITY";
            case "TNS", "TRUST_AND_SAFETY", "SAFETY" -> "MODERATION";
            case "CS", "CUSTOMER_SUPPORT" -> "SUPPORT";
            case "BANDWIDTH", "NETWORK" -> "EGRESS";
            case "CPU", "MEMORY", "INSTANCE" -> "COMPUTE";
            case "S3", "BLOB", "OBJECT_STORE" -> "STORAGE";
            default -> UNKNOWN;
        };
    }

    /**
     * Relative cost intensity buckets (unitless relative scale, not currency):
     *
     * <ul>
     *   <li>{@code free}
     *   <li>{@code low}
     *   <li>{@code medium}
     *   <li>{@code high}
     *   <li>{@code very_high}
     *   <li>{@code unknown}
     * </ul>
     *
     * <p>When recording numeric micros/units, callers should map into these buckets rather than
     * emitting raw amounts.
     */
    public static String costBucket(String raw) {
        if (raw == null || raw.isBlank() || isForbiddenLabelValue(raw)) {
            return UNKNOWN;
        }
        String key = raw.trim().toLowerCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
        return switch (key) {
            case "free", "zero", "0" -> "free";
            case "low", "l" -> "low";
            case "medium", "med", "m" -> "medium";
            case "high", "h" -> "high";
            case "very_high", "vh", "extreme" -> "very_high";
            case "unknown" -> UNKNOWN;
            default -> UNKNOWN;
        };
    }

    /**
     * Maps a non-negative relative cost unit into a bucket. Scale is caller-defined (e.g. micros of
     * provisional unit cost); thresholds are fixed for low cardinality.
     */
    public static String costBucketFromUnits(Long units) {
        if (units == null || units < 0) {
            return UNKNOWN;
        }
        long u = units;
        if (u == 0) {
            return "free";
        }
        if (u < 100) {
            return "low";
        }
        if (u < 1_000) {
            return "medium";
        }
        if (u < 10_000) {
            return "high";
        }
        return "very_high";
    }

    public static String costBucketFromUnits(long units) {
        return costBucketFromUnits(Long.valueOf(units));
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
                || value.matches("free|low|medium|high|very_high")
                || SERVICE_CATEGORIES.contains(value.toUpperCase(Locale.ROOT))) {
            return false;
        }
        // Raw multi-digit currency / unit amounts.
        if (value.matches("^[0-9]+(\\.[0-9]+)?$") && !value.equals("0")) {
            return true;
        }
        return value.matches("(?i)^[0-9a-f]{16,}$");
    }
}
