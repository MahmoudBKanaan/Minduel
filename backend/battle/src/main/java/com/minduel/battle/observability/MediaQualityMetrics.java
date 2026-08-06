package com.minduel.battle.observability;

import com.minduel.battle.application.media.MediaQualityEventService.IceCandidateType;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Cardinality and privacy policy for {@code media.quality} (KB NFR-016 / NFR-037 §29 / media
 * observability).
 *
 * <p>Allowed labels only: {@code packet_loss_bucket}, {@code jitter_bucket}, {@code rtt_bucket},
 * {@code turn_usage}. Account IDs, vectors, aliases, report notes, tokens and other high-cardinality
 * private values are rejected. Raw RTT / jitter / packet-loss numbers are never used as labels.
 */
public final class MediaQualityMetrics {
    public static final String METRIC_NAME = "media.quality";

    public static final String LABEL_PACKET_LOSS_BUCKET = "packet_loss_bucket";
    public static final String LABEL_JITTER_BUCKET = "jitter_bucket";
    public static final String LABEL_RTT_BUCKET = "rtt_bucket";
    /** Whether the path used TURN/RELAY ({@code yes}/{@code no}/{@code unknown}). */
    public static final String LABEL_TURN_USAGE = "turn_usage";

    public static final Set<String> ALLOWED_LABELS =
            Set.of(LABEL_PACKET_LOSS_BUCKET, LABEL_JITTER_BUCKET, LABEL_RTT_BUCKET, LABEL_TURN_USAGE);

    public static final String UNKNOWN = "unknown";
    public static final String TURN_YES = "yes";
    public static final String TURN_NO = "no";

    private static final Pattern UUID =
            Pattern.compile("(?i)[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    private static final Pattern FORBIDDEN =
            Pattern.compile("(?i).*(token|bearer|authorization|affinity[_-]?vector|raw[_-]?vector|report[_-]?note|"
                    + "moderator[_-]?note|alias\\s*[=:]|account[_-]?id\\s*[=:]|user[_-]?id\\s*[=:]|"
                    + "participant[_-]?id\\s*[=:]|room[_-]?key|e2ee|audio|transcript).*");

    private MediaQualityMetrics() {}

    public static boolean isAllowedLabel(String label) {
        return label != null && ALLOWED_LABELS.contains(label);
    }

    /**
     * Packet loss ratio buckets (0.0–1.0):
     *
     * <ul>
     *   <li>{@code 0}
     *   <li>{@code 0_1pct}
     *   <li>{@code 1_5pct}
     *   <li>{@code 5_10pct}
     *   <li>{@code 10_25pct}
     *   <li>{@code 25pct_plus}
     *   <li>{@code unknown}
     * </ul>
     */
    public static String packetLossBucket(Double ratio) {
        if (ratio == null || ratio < 0.0 || ratio > 1.0) {
            return UNKNOWN;
        }
        if (ratio == 0.0) {
            return "0";
        }
        if (ratio <= 0.01) {
            return "0_1pct";
        }
        if (ratio <= 0.05) {
            return "1_5pct";
        }
        if (ratio <= 0.10) {
            return "5_10pct";
        }
        if (ratio <= 0.25) {
            return "10_25pct";
        }
        return "25pct_plus";
    }

    /**
     * Jitter buckets (milliseconds):
     *
     * <ul>
     *   <li>{@code lt_10ms}
     *   <li>{@code 10_30ms}
     *   <li>{@code 30_50ms}
     *   <li>{@code 50_100ms}
     *   <li>{@code ge_100ms}
     *   <li>{@code unknown}
     * </ul>
     */
    public static String jitterBucket(Double jitterMs) {
        if (jitterMs == null || jitterMs < 0) {
            return UNKNOWN;
        }
        double j = jitterMs;
        if (j < 10) {
            return "lt_10ms";
        }
        if (j < 30) {
            return "10_30ms";
        }
        if (j < 50) {
            return "30_50ms";
        }
        if (j < 100) {
            return "50_100ms";
        }
        return "ge_100ms";
    }

    /**
     * RTT buckets (milliseconds):
     *
     * <ul>
     *   <li>{@code lt_50ms}
     *   <li>{@code 50_100ms}
     *   <li>{@code 100_200ms}
     *   <li>{@code 200_400ms}
     *   <li>{@code ge_400ms}
     *   <li>{@code unknown}
     * </ul>
     */
    public static String rttBucket(Integer rttMs) {
        if (rttMs == null || rttMs < 0) {
            return UNKNOWN;
        }
        int r = rttMs;
        if (r < 50) {
            return "lt_50ms";
        }
        if (r < 100) {
            return "50_100ms";
        }
        if (r < 200) {
            return "100_200ms";
        }
        if (r < 400) {
            return "200_400ms";
        }
        return "ge_400ms";
    }

    /** TURN usage: RELAY ICE path → {@code yes}; host/srflx/prflx → {@code no}. */
    public static String turnUsage(IceCandidateType type) {
        if (type == null) {
            return UNKNOWN;
        }
        return type == IceCandidateType.RELAY ? TURN_YES : type == IceCandidateType.UNKNOWN ? UNKNOWN : TURN_NO;
    }

    public static String turnUsage(String raw) {
        if (raw == null || raw.isBlank() || isForbiddenLabelValue(raw)) {
            return UNKNOWN;
        }
        String key = raw.trim().toLowerCase(Locale.ROOT);
        if (TURN_YES.equals(key) || "true".equals(key) || "relay".equals(key) || "turn".equals(key)) {
            return TURN_YES;
        }
        if (TURN_NO.equals(key)
                || "false".equals(key)
                || "host".equals(key)
                || "srflx".equals(key)
                || "prflx".equals(key)) {
            return TURN_NO;
        }
        if (UNKNOWN.equals(key)) {
            return UNKNOWN;
        }
        return UNKNOWN;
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
        if (TURN_YES.equals(value)
                || TURN_NO.equals(value)
                || UNKNOWN.equals(value)
                || value.matches("0|0_1pct|1_5pct|5_10pct|10_25pct|25pct_plus|"
                        + "lt_10ms|10_30ms|30_50ms|50_100ms|ge_100ms|"
                        + "lt_50ms|50_100ms|100_200ms|200_400ms|ge_400ms")) {
            return false;
        }
        // Raw numeric samples are high-cardinality.
        if (value.matches("^[0-9]+(\\.[0-9]+)?$")) {
            return true;
        }
        return value.matches("(?i)^[0-9a-f]{16,}$");
    }
}
