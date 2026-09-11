package com.minduel.battle.observability;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Cardinality and privacy policy for {@code websocket.commands} (KB NFR-016 / NFR-037 §29).
 *
 * <p>Allowed labels only: {@code command_type}, {@code outcome_code} (accepted/rejected code),
 * {@code latency} (bucketed). Account IDs, vectors, aliases, report notes, tokens and other
 * high-cardinality private values are rejected. Raw millisecond latency is never used as a label.
 */
public final class WebsocketCommandsMetrics {
    public static final String METRIC_NAME = "websocket.commands";

    public static final String LABEL_COMMAND_TYPE = "command_type";
    /** Accepted / rejected outcome code (low-cardinality). */
    public static final String LABEL_OUTCOME_CODE = "outcome_code";
    /** Latency <em>bucket</em>, not raw duration. */
    public static final String LABEL_LATENCY = "latency";

    public static final Set<String> ALLOWED_LABELS = Set.of(LABEL_COMMAND_TYPE, LABEL_OUTCOME_CODE, LABEL_LATENCY);

    public static final String UNKNOWN = "unknown";

    private static final Set<String> COMMAND_TYPES = Set.of(
            "MATCH_ACCEPT",
            "COMPETITION_VOTE",
            "ANSWER_STARTED",
            "ANSWER_COMPLETED",
            "SUBMIT_PEER_SCORE",
            "SUBMIT_FAIRNESS_RESPONSE",
            "DISCUSSION_READY",
            "NEXT_ROUND_READY",
            "LEAVE_BATTLE",
            "HEARTBEAT",
            "ACK",
            "UNKNOWN");

    private static final Set<String> OUTCOME_CODES = Set.of(
            "ACCEPTED",
            "APPLIED",
            "DUPLICATE",
            "ACKNOWLEDGED",
            "REJECTED",
            "REJECTED_AUTH",
            "REJECTED_PROTOCOL",
            "REJECTED_VALIDATION",
            "REJECTED_STATE",
            "REJECTED_BACKPRESSURE",
            "REJECTED_UNKNOWN_TYPE",
            "ERROR",
            "UNKNOWN");

    private static final Pattern UUID =
            Pattern.compile("(?i)[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    private static final Pattern FORBIDDEN =
            Pattern.compile("(?i).*(token|bearer|authorization|affinity[_-]?vector|raw[_-]?vector|report[_-]?note|"
                    + "moderator[_-]?note|alias\\s*[=:]|account[_-]?id\\s*[=:]|user[_-]?id\\s*[=:]).*");

    private WebsocketCommandsMetrics() {}

    public static boolean isAllowedLabel(String label) {
        return label != null && ALLOWED_LABELS.contains(label);
    }

    public static String commandType(String raw) {
        if (raw == null || raw.isBlank() || isForbiddenLabelValue(raw)) {
            return "UNKNOWN";
        }
        String key = raw.trim().toUpperCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
        return COMMAND_TYPES.contains(key) ? key : "UNKNOWN";
    }

    public static String outcomeCode(String raw) {
        if (raw == null || raw.isBlank() || isForbiddenLabelValue(raw)) {
            return UNKNOWN;
        }
        String key = raw.trim().toUpperCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
        return OUTCOME_CODES.contains(key) ? key : UNKNOWN;
    }

    /**
     * Maps elapsed milliseconds to a fixed latency bucket label ({@code latency} tag value).
     *
     * <ul>
     *   <li>{@code lt_10ms}
     *   <li>{@code 10_50ms}
     *   <li>{@code 50_100ms}
     *   <li>{@code 100_250ms}
     *   <li>{@code 250_1000ms}
     *   <li>{@code ge_1000ms}
     *   <li>{@code unknown} for negative / null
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
        // Raw millisecond integers as labels are high-cardinality — only buckets allowed.
        if (value.matches("^[0-9]+$") && !value.equals("0")) {
            return true;
        }
        return value.matches("(?i)^[0-9a-f]{16,}$");
    }
}
