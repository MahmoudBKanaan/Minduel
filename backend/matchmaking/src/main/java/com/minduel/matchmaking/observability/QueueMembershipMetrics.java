package com.minduel.matchmaking.observability;

import com.minduel.matchmaking.domain.QueueMode;
import com.minduel.matchmaking.domain.QueuePartition;
import java.time.Duration;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Cardinality and privacy policy for {@code queue.membership} (KB NFR-016 / NFR-037 §29).
 *
 * <p>Allowed labels only: {@code language}, {@code mode}, {@code partition_bucket}, {@code
 * age_bucket}. Account IDs, vectors, aliases, report notes, tokens, competition version UUIDs and
 * other high-cardinality private values are rejected.
 */
public final class QueueMembershipMetrics {
    public static final String METRIC_NAME = "queue.membership";

    public static final String LABEL_LANGUAGE = "language";
    public static final String LABEL_MODE = "mode";
    public static final String LABEL_PARTITION_BUCKET = "partition_bucket";
    public static final String LABEL_AGE_BUCKET = "age_bucket";

    public static final Set<String> ALLOWED_LABELS =
            Set.of(LABEL_LANGUAGE, LABEL_MODE, LABEL_PARTITION_BUCKET, LABEL_AGE_BUCKET);

    public static final String UNKNOWN = "unknown";

    private static final Set<String> LANGUAGES = Set.of("en", "ar");
    private static final Set<String> MODES = Set.of("RANDOM", "COMPETITION");

    private static final Pattern UUID =
            Pattern.compile("(?i)[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    private static final Pattern FORBIDDEN =
            Pattern.compile("(?i).*(token|bearer|authorization|affinity[_-]?vector|raw[_-]?vector|report[_-]?note|"
                    + "moderator[_-]?note|alias\\s*[=:]|account[_-]?id\\s*[=:]|user[_-]?id\\s*[=:]).*");

    private QueueMembershipMetrics() {}

    public static boolean isAllowedLabel(String label) {
        return label != null && ALLOWED_LABELS.contains(label);
    }

    public static String language(String raw) {
        if (raw == null || raw.isBlank() || isForbiddenLabelValue(raw)) {
            return UNKNOWN;
        }
        String key = raw.trim().toLowerCase(Locale.ROOT);
        return LANGUAGES.contains(key) ? key : UNKNOWN;
    }

    public static String mode(String raw) {
        if (raw == null || raw.isBlank() || isForbiddenLabelValue(raw)) {
            return UNKNOWN;
        }
        String key = raw.trim().toUpperCase(Locale.ROOT);
        return MODES.contains(key) ? key : UNKNOWN;
    }

    public static String mode(QueueMode queueMode) {
        if (queueMode == null) {
            return UNKNOWN;
        }
        return mode(queueMode.name());
    }

    /**
     * Coarse partition bucket that never embeds competition version UUIDs or region/protocol detail
     * that would explode cardinality. Examples: {@code en_RANDOM}, {@code ar_COMPETITION}.
     */
    public static String partitionBucket(String language, String mode, String partitionKeyOrNull) {
        String lang = language(language);
        String modeLabel = mode(mode);
        if (UNKNOWN.equals(lang) || UNKNOWN.equals(modeLabel)) {
            return UNKNOWN;
        }
        // Explicitly refuse to echo full Redis partition keys (contain UUIDs for competition).
        if (partitionKeyOrNull != null && UUID.matcher(partitionKeyOrNull).find()) {
            return lang + "_" + modeLabel;
        }
        return lang + "_" + modeLabel;
    }

    public static String partitionBucket(QueuePartition partition) {
        if (partition == null) {
            return UNKNOWN;
        }
        return partitionBucket(partition.language(), partition.mode().name(), partition.key());
    }

    /**
     * Age of membership since join:
     *
     * <ul>
     *   <li>{@code 0_30s}
     *   <li>{@code 30_120s}
     *   <li>{@code 2_5m}
     *   <li>{@code 5m_plus}
     *   <li>{@code unknown}
     * </ul>
     */
    public static String ageBucket(Duration age) {
        if (age == null || age.isNegative()) {
            return UNKNOWN;
        }
        long seconds = age.getSeconds();
        if (seconds < 30) {
            return "0_30s";
        }
        if (seconds < 120) {
            return "30_120s";
        }
        if (seconds < 300) {
            return "2_5m";
        }
        return "5m_plus";
    }

    public static String ageBucketMillis(long ageMillis) {
        return ageBucket(Duration.ofMillis(ageMillis));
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
        if (UUID.matcher(value).find() && value.contains(":")) {
            // Full partition keys like queue:en:COMPETITION:<uuid>:...
            return true;
        }
        if (UUID.matcher(value).matches()) {
            return true;
        }
        return value.matches("(?i)^[0-9a-f]{16,}$") || value.matches("^[0-9]{6,}$");
    }
}
