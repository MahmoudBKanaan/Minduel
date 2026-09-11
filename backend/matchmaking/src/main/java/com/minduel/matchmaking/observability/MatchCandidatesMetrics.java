package com.minduel.matchmaking.observability;

import com.minduel.matchmaking.application.CandidateRetrievalService.RetrievalStrategy;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Cardinality and privacy policy for {@code match.candidates} (KB NFR-016 / NFR-037 §29).
 *
 * <p>Allowed labels only: {@code candidate_count_bucket}, {@code retrieval_mode}, {@code latency}
 * (bucketed). Account IDs, vectors, aliases, report notes, tokens and other high-cardinality private
 * values are rejected. Raw candidate counts and raw millisecond latency are never used as labels.
 */
public final class MatchCandidatesMetrics {
    public static final String METRIC_NAME = "match.candidates";

    public static final String LABEL_CANDIDATE_COUNT_BUCKET = "candidate_count_bucket";
    public static final String LABEL_RETRIEVAL_MODE = "retrieval_mode";
    /** Latency <em>bucket</em>, not raw duration. */
    public static final String LABEL_LATENCY = "latency";

    public static final Set<String> ALLOWED_LABELS =
            Set.of(LABEL_CANDIDATE_COUNT_BUCKET, LABEL_RETRIEVAL_MODE, LABEL_LATENCY);

    public static final String UNKNOWN = "unknown";

    private static final Set<String> RETRIEVAL_MODES =
            Set.of("EXACT_SCAN", "APPROXIMATE_HNSW_THEN_EXACT_RERANK", "APPROXIMATE", "EXACT", "UNKNOWN");

    private static final Pattern UUID =
            Pattern.compile("(?i)[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    private static final Pattern FORBIDDEN =
            Pattern.compile("(?i).*(token|bearer|authorization|affinity[_-]?vector|raw[_-]?vector|report[_-]?note|"
                    + "moderator[_-]?note|alias\\s*[=:]|account[_-]?id\\s*[=:]|user[_-]?id\\s*[=:]).*");

    private MatchCandidatesMetrics() {}

    public static boolean isAllowedLabel(String label) {
        return label != null && ALLOWED_LABELS.contains(label);
    }

    /**
     * Buckets returned / considered candidate counts:
     *
     * <ul>
     *   <li>{@code 0}
     *   <li>{@code 1_10}
     *   <li>{@code 11_50}
     *   <li>{@code 51_100}
     *   <li>{@code 101_1000}
     *   <li>{@code 1001_10000}
     *   <li>{@code 10000_plus}
     *   <li>{@code unknown}
     * </ul>
     */
    public static String candidateCountBucket(Long count) {
        if (count == null || count < 0) {
            return UNKNOWN;
        }
        long n = count;
        if (n == 0) {
            return "0";
        }
        if (n <= 10) {
            return "1_10";
        }
        if (n <= 50) {
            return "11_50";
        }
        if (n <= 100) {
            return "51_100";
        }
        if (n <= 1_000) {
            return "101_1000";
        }
        if (n <= 10_000) {
            return "1001_10000";
        }
        return "10000_plus";
    }

    public static String candidateCountBucket(long count) {
        return candidateCountBucket(Long.valueOf(count));
    }

    public static String retrievalMode(String raw) {
        if (raw == null || raw.isBlank() || isForbiddenLabelValue(raw)) {
            return UNKNOWN;
        }
        String key = raw.trim().toUpperCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
        if ("EXACT_SCAN".equals(key) || "EXACT".equals(key)) {
            return "EXACT_SCAN";
        }
        if ("APPROXIMATE_HNSW_THEN_EXACT_RERANK".equals(key)
                || "APPROXIMATE".equals(key)
                || "APPROXIMATE_HNSW".equals(key)) {
            return "APPROXIMATE_HNSW_THEN_EXACT_RERANK";
        }
        return RETRIEVAL_MODES.contains(key) ? key : UNKNOWN;
    }

    public static String retrievalMode(RetrievalStrategy strategy) {
        if (strategy == null) {
            return UNKNOWN;
        }
        return retrievalMode(strategy.name());
    }

    /**
     * Maps elapsed milliseconds to a fixed latency bucket label.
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
    public static String latencyBucket(Long elapsedMillis) {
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

    public static String latencyBucket(long elapsedMillis) {
        return latencyBucket(Long.valueOf(elapsedMillis));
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
        // Raw multi-digit counts / ms are high-cardinality except allow-listed bucket tokens.
        if (value.matches("^[0-9]{2,}$")) {
            return true;
        }
        return value.matches("(?i)^[0-9a-f]{16,}$");
    }
}
