package com.minduel.battle.observability;

import java.util.Set;
import java.util.regex.Pattern;

/**
 * Cardinality and privacy policy for {@code peer_score.submissions} (KB NFR-016 / NFR-037 §29 /
 * peer-scoring FR-022).
 *
 * <p>Allowed labels only: {@code score_bucket}, {@code ack_latency} (acknowledgement latency bucket).
 * No account IDs, participant IDs, vectors, aliases, report notes, tokens or other high-cardinality
 * private values. Raw scores outside 0–10 buckets and raw millisecond latency are rejected.
 */
public final class PeerScoreSubmissionsMetrics {
    public static final String METRIC_NAME = "peer_score.submissions";

    public static final String LABEL_SCORE_BUCKET = "score_bucket";
    /** Acknowledgement latency <em>bucket</em>, not raw duration. */
    public static final String LABEL_ACK_LATENCY = "ack_latency";

    public static final Set<String> ALLOWED_LABELS = Set.of(LABEL_SCORE_BUCKET, LABEL_ACK_LATENCY);

    public static final String UNKNOWN = "unknown";

    private static final Pattern UUID =
            Pattern.compile("(?i)[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    private static final Pattern FORBIDDEN =
            Pattern.compile("(?i).*(token|bearer|authorization|affinity[_-]?vector|raw[_-]?vector|report[_-]?note|"
                    + "moderator[_-]?note|alias\\s*[=:]|account[_-]?id\\s*[=:]|user[_-]?id\\s*[=:]|"
                    + "participant[_-]?id\\s*[=:]).*");

    private PeerScoreSubmissionsMetrics() {}

    public static boolean isAllowedLabel(String label) {
        return label != null && ALLOWED_LABELS.contains(label);
    }

    /**
     * Peer scores are integers 0–10 (KB BR-018). Each exact score is its own low-cardinality bucket;
     * out-of-range values become {@code unknown}.
     */
    public static String scoreBucket(Integer score) {
        if (score == null || score < 0 || score > 10) {
            return UNKNOWN;
        }
        return Integer.toString(score);
    }

    public static String scoreBucket(int score) {
        return scoreBucket(Integer.valueOf(score));
    }

    /**
     * Acknowledgement latency buckets:
     *
     * <ul>
     *   <li>{@code lt_10ms}
     *   <li>{@code 10_50ms}
     *   <li>{@code 50_100ms}
     *   <li>{@code 100_250ms}
     *   <li>{@code 250_1000ms}
     *   <li>{@code ge_1000ms}
     *   <li>{@code unknown}
     * </ul>
     */
    public static String ackLatencyBucket(Long elapsedMillis) {
        if (elapsedMillis == null || elapsedMillis < 0) {
            return UNKNOWN;
        }
        long ms = elapsedMillis;
        if (ms < 10) {
            return "lt_10ms";
        }
        if (ms < 50) {
            return "10_50ms";
        }
        if (ms < 100) {
            return "50_100ms";
        }
        if (ms < 250) {
            return "100_250ms";
        }
        if (ms < 1000) {
            return "250_1000ms";
        }
        return "ge_1000ms";
    }

    public static String ackLatencyBucket(long elapsedMillis) {
        return ackLatencyBucket(Long.valueOf(elapsedMillis));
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
        // Allowed: score 0–10, latency buckets, unknown.
        if (value.matches("^(10|[0-9])$")) {
            return false;
        }
        if (value.matches("lt_10ms|10_50ms|50_100ms|100_250ms|250_1000ms|ge_1000ms|unknown")) {
            return false;
        }
        // Raw multi-digit ms or opaque tokens.
        if (value.matches("^[0-9]{2,}$")) {
            return true;
        }
        return value.matches("(?i)^[0-9a-f]{16,}$");
    }
}
