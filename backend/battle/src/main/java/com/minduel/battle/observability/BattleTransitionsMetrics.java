package com.minduel.battle.observability;

import com.minduel.battle.domain.BattleState;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Cardinality and privacy policy for {@code battle.transitions} (KB NFR-016 / NFR-037 §29).
 *
 * <p>Allowed labels only: {@code from}, {@code to}, {@code outcome} (accepted/rejected), {@code
 * latency} (bucketed). Account IDs, vectors, aliases, report notes, tokens and other high-cardinality
 * private values are rejected.
 */
public final class BattleTransitionsMetrics {
    public static final String METRIC_NAME = "battle.transitions";

    public static final String LABEL_FROM = "from";
    public static final String LABEL_TO = "to";
    /** Accepted / rejected transition decision. */
    public static final String LABEL_OUTCOME = "outcome";
    /** Latency <em>bucket</em>, not raw duration. */
    public static final String LABEL_LATENCY = "latency";

    public static final Set<String> ALLOWED_LABELS = Set.of(LABEL_FROM, LABEL_TO, LABEL_OUTCOME, LABEL_LATENCY);

    public static final String UNKNOWN = "unknown";
    public static final String ACCEPTED = "accepted";
    public static final String REJECTED = "rejected";

    private static final Set<String> STATES = Set.of(
            "RESERVED",
            "CONNECTING_CONTROL",
            "CONNECTING_MEDIA",
            "NEGOTIATING_COMPETITION",
            "PREPARING_ROUNDS",
            "ACTIVE",
            "RECOVERING",
            "FINALISING",
            "COMPLETED",
            "TERMINATED",
            "UNKNOWN");

    private static final Pattern UUID =
            Pattern.compile("(?i)[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    private static final Pattern FORBIDDEN =
            Pattern.compile("(?i).*(token|bearer|authorization|affinity[_-]?vector|raw[_-]?vector|report[_-]?note|"
                    + "moderator[_-]?note|alias\\s*[=:]|account[_-]?id\\s*[=:]|user[_-]?id\\s*[=:]|"
                    + "participant[_-]?id\\s*[=:]).*");

    private BattleTransitionsMetrics() {}

    public static boolean isAllowedLabel(String label) {
        return label != null && ALLOWED_LABELS.contains(label);
    }

    public static String stateLabel(String raw) {
        if (raw == null || raw.isBlank() || isForbiddenLabelValue(raw)) {
            return UNKNOWN;
        }
        String key = raw.trim().toUpperCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
        return STATES.contains(key) ? key : UNKNOWN;
    }

    public static String stateLabel(BattleState state) {
        if (state == null) {
            return UNKNOWN;
        }
        return stateLabel(state.name());
    }

    public static String outcome(String raw) {
        if (raw == null || raw.isBlank() || isForbiddenLabelValue(raw)) {
            return UNKNOWN;
        }
        String key = raw.trim().toLowerCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
        if (ACCEPTED.equals(key) || "accept".equals(key) || "true".equals(key) || "ok".equals(key)) {
            return ACCEPTED;
        }
        if (REJECTED.equals(key)
                || "reject".equals(key)
                || "false".equals(key)
                || "denied".equals(key)
                || "illegal".equals(key)) {
            return REJECTED;
        }
        return UNKNOWN;
    }

    public static String outcome(boolean accepted) {
        return accepted ? ACCEPTED : REJECTED;
    }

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
        if (ACCEPTED.equals(value)
                || REJECTED.equals(value)
                || UNKNOWN.equals(value)
                || value.matches("lt_10ms|10_50ms|50_100ms|100_250ms|250_1000ms|ge_1000ms")) {
            return false;
        }
        if (STATES.contains(value.toUpperCase(Locale.ROOT))) {
            return false;
        }
        // Raw millisecond integers are high-cardinality.
        if (value.matches("^[0-9]+$")) {
            return true;
        }
        return value.matches("(?i)^[0-9a-f]{16,}$");
    }
}
