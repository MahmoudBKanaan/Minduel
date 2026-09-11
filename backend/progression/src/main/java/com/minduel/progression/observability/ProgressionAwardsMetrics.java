package com.minduel.progression.observability;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Cardinality and privacy policy for {@code progression.awards} (KB NFR-016 / NFR-037 §29 / D-015).
 *
 * <p>Allowed labels only: {@code applied}, {@code held}, {@code pending} (one-hot status flags) and
 * {@code amount_bucket}. Account IDs, vectors, aliases, report notes, tokens and other
 * high-cardinality private values are rejected. Raw XP amounts are never used as labels.
 */
public final class ProgressionAwardsMetrics {
    public static final String METRIC_NAME = "progression.awards";

    public static final String LABEL_APPLIED = "applied";
    public static final String LABEL_HELD = "held";
    public static final String LABEL_PENDING = "pending";
    public static final String LABEL_AMOUNT_BUCKET = "amount_bucket";

    public static final Set<String> ALLOWED_LABELS =
            Set.of(LABEL_APPLIED, LABEL_HELD, LABEL_PENDING, LABEL_AMOUNT_BUCKET);

    public static final String TRUE = "true";
    public static final String FALSE = "false";
    public static final String UNKNOWN = "unknown";

    public enum Status {
        APPLIED,
        HELD,
        PENDING
    }

    private static final Pattern UUID =
            Pattern.compile("(?i)[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    private static final Pattern FORBIDDEN =
            Pattern.compile("(?i).*(token|bearer|authorization|affinity[_-]?vector|raw[_-]?vector|report[_-]?note|"
                    + "moderator[_-]?note|alias\\s*[=:]|account[_-]?id\\s*[=:]|user[_-]?id\\s*[=:]).*");

    private ProgressionAwardsMetrics() {}

    public static boolean isAllowedLabel(String label) {
        return label != null && ALLOWED_LABELS.contains(label);
    }

    public static Map<String, String> statusTags(Status status) {
        Status resolved = status == null ? Status.PENDING : status;
        Map<String, String> tags = new LinkedHashMap<>();
        tags.put(LABEL_APPLIED, FALSE);
        tags.put(LABEL_HELD, FALSE);
        tags.put(LABEL_PENDING, FALSE);
        switch (resolved) {
            case APPLIED -> tags.put(LABEL_APPLIED, TRUE);
            case HELD -> tags.put(LABEL_HELD, TRUE);
            case PENDING -> tags.put(LABEL_PENDING, TRUE);
        }
        return Map.copyOf(tags);
    }

    public static Status status(String raw) {
        if (raw == null || raw.isBlank() || isForbiddenLabelValue(raw)) {
            return Status.PENDING;
        }
        String key = raw.trim().toUpperCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
        return switch (key) {
            case "APPLIED", "APPLY", "APPLIED_OK" -> Status.APPLIED;
            case "HELD", "HOLD" -> Status.HELD;
            case "PENDING", "QUEUED" -> Status.PENDING;
            // Reversed / cancelled awards are observed as held for aggregate privacy.
            case "REVERSED" -> Status.HELD;
            default -> Status.PENDING;
        };
    }

    /**
     * Experience amount buckets (winner XP is adj×0.01 in \[0, 1\] per D-015 / ExperienceAward):
     *
     * <ul>
     *   <li>{@code 0}
     *   <li>{@code 0_0.25}
     *   <li>{@code 0.25_0.50}
     *   <li>{@code 0.50_0.75}
     *   <li>{@code 0.75_1.00}
     *   <li>{@code unknown}
     * </ul>
     */
    public static String amountBucket(BigDecimal amount) {
        if (amount == null) {
            return UNKNOWN;
        }
        try {
            if (amount.compareTo(BigDecimal.ZERO) < 0 || amount.compareTo(BigDecimal.ONE) > 0) {
                return UNKNOWN;
            }
            if (amount.compareTo(BigDecimal.ZERO) == 0) {
                return "0";
            }
            if (amount.compareTo(new BigDecimal("0.25")) <= 0) {
                return "0_0.25";
            }
            if (amount.compareTo(new BigDecimal("0.50")) <= 0) {
                return "0.25_0.50";
            }
            if (amount.compareTo(new BigDecimal("0.75")) <= 0) {
                return "0.50_0.75";
            }
            return "0.75_1.00";
        } catch (NumberFormatException ex) {
            return UNKNOWN;
        }
    }

    public static String amountBucket(double amount) {
        return amountBucket(BigDecimal.valueOf(amount));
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
        if (TRUE.equals(value)
                || FALSE.equals(value)
                || UNKNOWN.equals(value)
                || value.matches("0|0_0\\.25|0\\.25_0\\.50|0\\.50_0\\.75|0\\.75_1\\.00")) {
            return false;
        }
        // Raw floating XP amounts are high-cardinality.
        if (value.matches("^[0-9]+(\\.[0-9]+)?$") && !value.equals("0")) {
            return true;
        }
        return value.matches("(?i)^[0-9a-f]{16,}$");
    }
}
