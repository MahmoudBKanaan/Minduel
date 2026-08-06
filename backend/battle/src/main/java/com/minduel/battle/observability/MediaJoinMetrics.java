package com.minduel.battle.observability;

import com.minduel.battle.application.media.MediaQualityEventService.IceCandidateType;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Cardinality and privacy policy for {@code media.join} (KB NFR-016 / NFR-037 §29 / media
 * observability).
 *
 * <p>Allowed labels only: {@code outcome} (success/failure), {@code duration} (bucketed join time),
 * {@code candidate_type} (ICE candidate class). Account IDs, vectors, aliases, report notes, tokens
 * and other high-cardinality private values are rejected.
 */
public final class MediaJoinMetrics {
    public static final String METRIC_NAME = "media.join";

    /** success / failure */
    public static final String LABEL_OUTCOME = "outcome";
    /** Join duration <em>bucket</em>, not raw milliseconds. */
    public static final String LABEL_DURATION = "duration";

    public static final String LABEL_CANDIDATE_TYPE = "candidate_type";

    public static final Set<String> ALLOWED_LABELS = Set.of(LABEL_OUTCOME, LABEL_DURATION, LABEL_CANDIDATE_TYPE);

    public static final String UNKNOWN = "unknown";
    public static final String SUCCESS = "success";
    public static final String FAILURE = "failure";

    private static final Set<String> CANDIDATE_TYPES = Set.of("HOST", "SRFLX", "PRFLX", "RELAY", "UNKNOWN");

    private static final Pattern UUID =
            Pattern.compile("(?i)[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    private static final Pattern FORBIDDEN =
            Pattern.compile("(?i).*(token|bearer|authorization|affinity[_-]?vector|raw[_-]?vector|report[_-]?note|"
                    + "moderator[_-]?note|alias\\s*[=:]|account[_-]?id\\s*[=:]|user[_-]?id\\s*[=:]|"
                    + "participant[_-]?id\\s*[=:]|room[_-]?key|e2ee).*");

    private MediaJoinMetrics() {}

    public static boolean isAllowedLabel(String label) {
        return label != null && ALLOWED_LABELS.contains(label);
    }

    public static String outcome(String raw) {
        if (raw == null || raw.isBlank() || isForbiddenLabelValue(raw)) {
            return UNKNOWN;
        }
        String key = raw.trim().toLowerCase(Locale.ROOT);
        if (SUCCESS.equals(key) || "ok".equals(key) || "true".equals(key) || "joined".equals(key)) {
            return SUCCESS;
        }
        if (FAILURE.equals(key)
                || "fail".equals(key)
                || "failed".equals(key)
                || "false".equals(key)
                || "error".equals(key)) {
            return FAILURE;
        }
        return UNKNOWN;
    }

    public static String outcome(boolean success) {
        return success ? SUCCESS : FAILURE;
    }

    /**
     * Join duration buckets (milliseconds from grant/connect start to established):
     *
     * <ul>
     *   <li>{@code lt_100ms}
     *   <li>{@code 100_500ms}
     *   <li>{@code 500_1000ms}
     *   <li>{@code 1_3s}
     *   <li>{@code 3_10s}
     *   <li>{@code ge_10s}
     *   <li>{@code unknown}
     * </ul>
     */
    public static String durationBucket(Long elapsedMillis) {
        if (elapsedMillis == null || elapsedMillis < 0) {
            return UNKNOWN;
        }
        long ms = elapsedMillis;
        if (ms < 100) {
            return "lt_100ms";
        }
        if (ms < 500) {
            return "100_500ms";
        }
        if (ms < 1000) {
            return "500_1000ms";
        }
        if (ms < 3000) {
            return "1_3s";
        }
        if (ms < 10_000) {
            return "3_10s";
        }
        return "ge_10s";
    }

    public static String durationBucket(long elapsedMillis) {
        return durationBucket(Long.valueOf(elapsedMillis));
    }

    public static String candidateType(String raw) {
        if (raw == null || raw.isBlank() || isForbiddenLabelValue(raw)) {
            return UNKNOWN;
        }
        String key = raw.trim().toUpperCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
        return CANDIDATE_TYPES.contains(key) ? key : UNKNOWN;
    }

    public static String candidateType(IceCandidateType type) {
        if (type == null) {
            return UNKNOWN;
        }
        return candidateType(type.name());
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
        if (SUCCESS.equals(value)
                || FAILURE.equals(value)
                || UNKNOWN.equals(value)
                || value.matches("lt_100ms|100_500ms|500_1000ms|1_3s|3_10s|ge_10s")
                || CANDIDATE_TYPES.contains(value.toUpperCase(Locale.ROOT))) {
            return false;
        }
        if (value.matches("^[0-9]+$")) {
            return true;
        }
        return value.matches("(?i)^[0-9a-f]{16,}$");
    }
}
