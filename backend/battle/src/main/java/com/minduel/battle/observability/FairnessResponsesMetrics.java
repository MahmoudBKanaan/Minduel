package com.minduel.battle.observability;

import com.minduel.battle.domain.FairnessResponse;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Cardinality and privacy policy for {@code fairness.responses} (KB NFR-016 / NFR-037 §29 /
 * FR-025 / BR-020–BR-022).
 *
 * <p>Allowed labels only: {@code FAIR}, {@code UNFAIR}, {@code NO_RESPONSE} as one-hot aggregate
 * flags ({@code true}/{@code false}). Account IDs, vectors, aliases, report notes, tokens and other
 * high-cardinality private values are rejected.
 */
public final class FairnessResponsesMetrics {
    public static final String METRIC_NAME = "fairness.responses";

    public static final String LABEL_FAIR = "FAIR";
    public static final String LABEL_UNFAIR = "UNFAIR";
    public static final String LABEL_NO_RESPONSE = "NO_RESPONSE";

    public static final Set<String> ALLOWED_LABELS = Set.of(LABEL_FAIR, LABEL_UNFAIR, LABEL_NO_RESPONSE);

    public static final String TRUE = "true";
    public static final String FALSE = "false";

    public enum Aggregate {
        FAIR,
        UNFAIR,
        NO_RESPONSE
    }

    private static final Pattern UUID =
            Pattern.compile("(?i)[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    private static final Pattern FORBIDDEN =
            Pattern.compile("(?i).*(token|bearer|authorization|affinity[_-]?vector|raw[_-]?vector|report[_-]?note|"
                    + "moderator[_-]?note|alias\\s*[=:]|account[_-]?id\\s*[=:]|user[_-]?id\\s*[=:]|"
                    + "participant[_-]?id\\s*[=:]).*");

    private FairnessResponsesMetrics() {}

    public static boolean isAllowedLabel(String label) {
        return label != null && ALLOWED_LABELS.contains(label);
    }

    /** One-hot aggregate tags (exactly one {@code true}). */
    public static Map<String, String> aggregateTags(Aggregate aggregate) {
        Aggregate resolved = aggregate == null ? Aggregate.NO_RESPONSE : aggregate;
        Map<String, String> tags = new LinkedHashMap<>();
        tags.put(LABEL_FAIR, FALSE);
        tags.put(LABEL_UNFAIR, FALSE);
        tags.put(LABEL_NO_RESPONSE, FALSE);
        switch (resolved) {
            case FAIR -> tags.put(LABEL_FAIR, TRUE);
            case UNFAIR -> tags.put(LABEL_UNFAIR, TRUE);
            case NO_RESPONSE -> tags.put(LABEL_NO_RESPONSE, TRUE);
        }
        return Map.copyOf(tags);
    }

    public static Aggregate aggregate(String raw) {
        if (raw == null || raw.isBlank() || isForbiddenLabelValue(raw)) {
            return Aggregate.NO_RESPONSE;
        }
        String key = raw.trim().toUpperCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
        return switch (key) {
            case "FAIR" -> Aggregate.FAIR;
            case "UNFAIR" -> Aggregate.UNFAIR;
            case "NO_RESPONSE", "TIMEOUT", "NONE" -> Aggregate.NO_RESPONSE;
            default -> Aggregate.NO_RESPONSE;
        };
    }

    public static Aggregate aggregate(FairnessResponse.Verdict verdict) {
        if (verdict == null) {
            return Aggregate.NO_RESPONSE;
        }
        return switch (verdict) {
            case FAIR -> Aggregate.FAIR;
            case UNFAIR -> Aggregate.UNFAIR;
            case NO_RESPONSE -> Aggregate.NO_RESPONSE;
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
        if (TRUE.equals(value) || FALSE.equals(value)) {
            return false;
        }
        return value.matches("(?i)^[0-9a-f]{16,}$") || value.matches("^[0-9]{6,}$");
    }
}
