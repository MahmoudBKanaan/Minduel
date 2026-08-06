package com.minduel.safety.observability;

import com.minduel.safety.domain.ReportReason;
import java.time.Duration;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Cardinality and privacy policy for {@code safety.reports} (KB NFR-016 / NFR-037 §29 / §15).
 *
 * <p>Allowed labels only: {@code reason_category}, {@code severity}, {@code status}, {@code
 * sla_bucket}. Account IDs, vectors, aliases, report notes, tokens and other high-cardinality private
 * values are rejected. Report narratives and free-text reasons never become labels.
 */
public final class SafetyReportsMetrics {
    public static final String METRIC_NAME = "safety.reports";

    public static final String LABEL_REASON_CATEGORY = "reason_category";
    public static final String LABEL_SEVERITY = "severity";
    public static final String LABEL_STATUS = "status";
    public static final String LABEL_SLA_BUCKET = "sla_bucket";

    public static final Set<String> ALLOWED_LABELS =
            Set.of(LABEL_REASON_CATEGORY, LABEL_SEVERITY, LABEL_STATUS, LABEL_SLA_BUCKET);

    public static final String UNKNOWN = "unknown";

    private static final Set<String> REASON_CATEGORIES = Set.of(
            "HARASSMENT",
            "HATE",
            "THREAT",
            "SEXUAL_CONTENT",
            "PERSONAL_DATA",
            "SPAM",
            "IMPERSONATION",
            "SELF_HARM_RISK",
            "ILLEGAL_ACTIVITY",
            "OTHER",
            "UNKNOWN");

    private static final Set<String> SEVERITIES = Set.of("LOW", "MEDIUM", "HIGH", "CRITICAL", "UNKNOWN");

    private static final Set<String> STATUSES =
            Set.of("SUBMITTED", "TRIAGED", "INVESTIGATING", "RESOLVED", "DISMISSED", "UNKNOWN");

    private static final Pattern UUID =
            Pattern.compile("(?i)[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    private static final Pattern FORBIDDEN =
            Pattern.compile("(?i).*(token|bearer|authorization|affinity[_-]?vector|raw[_-]?vector|report[_-]?note|"
                    + "moderator[_-]?note|alias\\s*[=:]|account[_-]?id\\s*[=:]|user[_-]?id\\s*[=:]|"
                    + "narrative|ciphertext).*");

    private SafetyReportsMetrics() {}

    public static boolean isAllowedLabel(String label) {
        return label != null && ALLOWED_LABELS.contains(label);
    }

    public static String reasonCategory(String raw) {
        if (raw == null || raw.isBlank() || isForbiddenLabelValue(raw)) {
            return UNKNOWN;
        }
        String key = raw.trim().toUpperCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
        return REASON_CATEGORIES.contains(key) ? key : UNKNOWN;
    }

    public static String reasonCategory(ReportReason reason) {
        if (reason == null) {
            return UNKNOWN;
        }
        return reasonCategory(reason.code());
    }

    public static String severity(String raw) {
        if (raw == null || raw.isBlank() || isForbiddenLabelValue(raw)) {
            return UNKNOWN;
        }
        String key = raw.trim().toUpperCase(Locale.ROOT);
        return SEVERITIES.contains(key) ? key : UNKNOWN;
    }

    public static String status(String raw) {
        if (raw == null || raw.isBlank() || isForbiddenLabelValue(raw)) {
            return UNKNOWN;
        }
        String key = raw.trim().toUpperCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
        return STATUSES.contains(key) ? key : UNKNOWN;
    }

    /**
     * Age of report relative to severity SLA targets (KB §15.6):
     *
     * <ul>
     *   <li>{@code within_sla}
     *   <li>{@code near_breach} — ≥75% of SLA elapsed
     *   <li>{@code breached}
     *   <li>{@code unknown}
     * </ul>
     */
    public static String slaBucket(String severity, Duration age) {
        if (age == null || age.isNegative()) {
            return UNKNOWN;
        }
        Duration sla = slaForSeverity(severity);
        if (sla == null || sla.isZero() || sla.isNegative()) {
            return UNKNOWN;
        }
        if (age.compareTo(sla) >= 0) {
            return "breached";
        }
        long thresholdMillis = (sla.toMillis() * 3) / 4;
        if (age.toMillis() >= thresholdMillis) {
            return "near_breach";
        }
        return "within_sla";
    }

    public static String slaBucket(String severity, long ageMillis) {
        return slaBucket(severity, Duration.ofMillis(ageMillis));
    }

    /** Critical 15m / High 2h / Medium 24h / Low 72h (aligned with SafetySlaMonitor). */
    public static Duration slaForSeverity(String severity) {
        String sev = severity(severity);
        return switch (sev) {
            case "CRITICAL" -> Duration.ofMinutes(15);
            case "HIGH" -> Duration.ofHours(2);
            case "MEDIUM" -> Duration.ofHours(24);
            case "LOW" -> Duration.ofHours(72);
            default -> null;
        };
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
                || value.matches("within_sla|near_breach|breached")
                || REASON_CATEGORIES.contains(value.toUpperCase(Locale.ROOT))
                || SEVERITIES.contains(value.toUpperCase(Locale.ROOT))
                || STATUSES.contains(value.toUpperCase(Locale.ROOT))) {
            return false;
        }
        return value.matches("(?i)^[0-9a-f]{16,}$") || value.matches("^[0-9]{6,}$");
    }
}
