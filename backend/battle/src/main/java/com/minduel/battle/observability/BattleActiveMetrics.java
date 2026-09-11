package com.minduel.battle.observability;

import com.minduel.battle.domain.BattleState;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Cardinality and privacy policy for {@code battle.active} (KB NFR-016 / NFR-037 §29).
 *
 * <p>Allowed labels only: {@code state}, {@code round}. No participant IDs, account IDs, vectors,
 * aliases, report notes, tokens or other high-cardinality private values.
 */
public final class BattleActiveMetrics {
    public static final String METRIC_NAME = "battle.active";

    public static final String LABEL_STATE = "state";
    public static final String LABEL_ROUND = "round";

    public static final Set<String> ALLOWED_LABELS = Set.of(LABEL_STATE, LABEL_ROUND);

    public static final String UNKNOWN = "unknown";
    public static final String ROUND_NONE = "none";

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

    private BattleActiveMetrics() {}

    public static boolean isAllowedLabel(String label) {
        return label != null && ALLOWED_LABELS.contains(label);
    }

    public static String state(String raw) {
        if (raw == null || raw.isBlank() || isForbiddenLabelValue(raw)) {
            return UNKNOWN;
        }
        String key = raw.trim().toUpperCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
        return STATES.contains(key) ? key : UNKNOWN;
    }

    public static String state(BattleState battleState) {
        if (battleState == null) {
            return UNKNOWN;
        }
        return state(battleState.name());
    }

    /**
     * Round label: {@code none} when not in rounds, {@code 1}…{@code 10} for active rounds, otherwise
     * {@code unknown}. Never embeds participant identifiers.
     */
    public static String round(Integer roundNumber) {
        if (roundNumber == null) {
            return ROUND_NONE;
        }
        if (roundNumber < 1 || roundNumber > 10) {
            return UNKNOWN;
        }
        return Integer.toString(roundNumber);
    }

    public static String round(int roundNumber) {
        return round(Integer.valueOf(roundNumber));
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
        // Round numbers 1–10 and "none" are allowed; multi-digit high counts are not.
        if (value.matches("^[1-9]$|^10$|^none$")) {
            return false;
        }
        if (STATES.contains(value.toUpperCase(Locale.ROOT))) {
            return false;
        }
        if (UNKNOWN.equalsIgnoreCase(value)) {
            return false;
        }
        return value.matches("(?i)^[0-9a-f]{16,}$") || value.matches("^[0-9]{3,}$");
    }
}
