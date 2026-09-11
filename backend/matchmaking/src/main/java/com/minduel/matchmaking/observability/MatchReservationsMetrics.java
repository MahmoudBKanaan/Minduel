package com.minduel.matchmaking.observability;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Cardinality and privacy policy for {@code match.reservations} (KB NFR-016 / NFR-037 §29).
 *
 * <p>Allowed labels only: {@code created}, {@code accepted}, {@code declined}, {@code expired},
 * {@code conflict}. Each is a low-cardinality boolean flag ({@code true}/{@code false}); events are
 * one-hot so exactly one flag is {@code true}. Account IDs, vectors, aliases, report notes, tokens
 * and other high-cardinality private values are rejected.
 */
public final class MatchReservationsMetrics {
    public static final String METRIC_NAME = "match.reservations";

    public static final String LABEL_CREATED = "created";
    public static final String LABEL_ACCEPTED = "accepted";
    public static final String LABEL_DECLINED = "declined";
    public static final String LABEL_EXPIRED = "expired";
    public static final String LABEL_CONFLICT = "conflict";

    public static final Set<String> ALLOWED_LABELS =
            Set.of(LABEL_CREATED, LABEL_ACCEPTED, LABEL_DECLINED, LABEL_EXPIRED, LABEL_CONFLICT);

    public static final String TRUE = "true";
    public static final String FALSE = "false";

    public enum Outcome {
        CREATED,
        ACCEPTED,
        DECLINED,
        EXPIRED,
        CONFLICT
    }

    private static final Pattern UUID =
            Pattern.compile("(?i)[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    private static final Pattern FORBIDDEN =
            Pattern.compile("(?i).*(token|bearer|authorization|affinity[_-]?vector|raw[_-]?vector|report[_-]?note|"
                    + "moderator[_-]?note|alias\\s*[=:]|account[_-]?id\\s*[=:]|user[_-]?id\\s*[=:]).*");

    private MatchReservationsMetrics() {}

    public static boolean isAllowedLabel(String label) {
        return label != null && ALLOWED_LABELS.contains(label);
    }

    /** One-hot boolean tags for the given outcome (exactly one {@code true}). */
    public static Map<String, String> outcomeTags(Outcome outcome) {
        Outcome resolved = outcome == null ? Outcome.CONFLICT : outcome;
        Map<String, String> tags = new LinkedHashMap<>();
        tags.put(LABEL_CREATED, FALSE);
        tags.put(LABEL_ACCEPTED, FALSE);
        tags.put(LABEL_DECLINED, FALSE);
        tags.put(LABEL_EXPIRED, FALSE);
        tags.put(LABEL_CONFLICT, FALSE);
        switch (resolved) {
            case CREATED -> tags.put(LABEL_CREATED, TRUE);
            case ACCEPTED -> tags.put(LABEL_ACCEPTED, TRUE);
            case DECLINED -> tags.put(LABEL_DECLINED, TRUE);
            case EXPIRED -> tags.put(LABEL_EXPIRED, TRUE);
            case CONFLICT -> tags.put(LABEL_CONFLICT, TRUE);
        }
        return Map.copyOf(tags);
    }

    public static Outcome outcome(String raw) {
        if (raw == null || raw.isBlank() || isForbiddenLabelValue(raw)) {
            return Outcome.CONFLICT;
        }
        String key = raw.trim().toUpperCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
        return switch (key) {
            case "CREATED", "CREATE", "OK", "RESERVED" -> Outcome.CREATED;
            case "ACCEPTED", "ACCEPT" -> Outcome.ACCEPTED;
            case "DECLINED", "DECLINE", "REJECTED" -> Outcome.DECLINED;
            case "EXPIRED", "EXPIRE", "TIMEOUT" -> Outcome.EXPIRED;
            case "CONFLICT",
                    "RESERVATION_EXISTS",
                    "NOT_IN_QUEUE",
                    "PARTITION_MISMATCH",
                    "LIVE_CONTEXT_MISMATCH",
                    "ELIGIBILITY_FAILED",
                    "INVALID_ARGS" -> Outcome.CONFLICT;
            default -> Outcome.CONFLICT;
        };
    }

    /** Sanitises a boolean flag label value to {@code true} or {@code false} only. */
    public static String booleanFlag(String raw) {
        if (raw == null || raw.isBlank() || isForbiddenLabelValue(raw)) {
            return FALSE;
        }
        String key = raw.trim().toLowerCase(Locale.ROOT);
        if (TRUE.equals(key) || "1".equals(key) || "yes".equals(key)) {
            return TRUE;
        }
        return FALSE;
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
        if (TRUE.equals(value) || FALSE.equals(value)) {
            return false;
        }
        return value.matches("(?i)^[0-9a-f]{16,}$") || value.matches("^[0-9]{6,}$");
    }
}
