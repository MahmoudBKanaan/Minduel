package com.minduel.battle.observability;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Cardinality and privacy policy for {@code websocket.connections} (KB NFR-016 / NFR-037 §29).
 *
 * <p>Allowed labels only: {@code state}, {@code close_reason}, {@code schema_version}. Account IDs,
 * vectors, aliases, report notes, tokens and other high-cardinality private values are rejected.
 */
public final class WebsocketConnectionsMetrics {
    public static final String METRIC_NAME = "websocket.connections";

    public static final String LABEL_STATE = "state";
    public static final String LABEL_CLOSE_REASON = "close_reason";
    public static final String LABEL_SCHEMA_VERSION = "schema_version";

    public static final Set<String> ALLOWED_LABELS = Set.of(LABEL_STATE, LABEL_CLOSE_REASON, LABEL_SCHEMA_VERSION);

    public static final String UNKNOWN = "unknown";

    private static final Set<String> STATES =
            Set.of("connecting", "open", "closing", "closed", "upgrade_rejected", "protocol_error", "unknown");
    private static final Set<String> CLOSE_REASONS = Set.of(
            "normal",
            "going_away",
            "protocol_violation",
            "auth_failed",
            "backpressure",
            "session_replaced",
            "server_shutdown",
            "idle_timeout",
            "schema_mismatch",
            "none",
            "unknown");
    private static final Set<String> SCHEMA_VERSIONS = Set.of("v1", "1", "1.0", "unknown");

    private static final Pattern UUID =
            Pattern.compile("(?i)[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    private static final Pattern FORBIDDEN =
            Pattern.compile("(?i).*(token|bearer|authorization|affinity[_-]?vector|raw[_-]?vector|report[_-]?note|"
                    + "moderator[_-]?note|alias\\s*[=:]|account[_-]?id\\s*[=:]|user[_-]?id\\s*[=:]).*");

    private WebsocketConnectionsMetrics() {}

    public static boolean isAllowedLabel(String label) {
        return label != null && ALLOWED_LABELS.contains(label);
    }

    public static String state(String raw) {
        return allowList(raw, STATES);
    }

    public static String closeReason(String raw) {
        return allowList(raw, CLOSE_REASONS);
    }

    public static String schemaVersion(String raw) {
        if (raw == null || raw.isBlank()) {
            return UNKNOWN;
        }
        String trimmed = raw.trim();
        if (isForbiddenLabelValue(trimmed) || UUID.matcher(trimmed).find()) {
            return UNKNOWN;
        }
        String lower = trimmed.toLowerCase(Locale.ROOT);
        if (SCHEMA_VERSIONS.contains(lower)) {
            return lower.equals("1.0") ? "1.0" : lower;
        }
        // Accept short schema tokens only (e.g. battle-ws-v1 → unknown unless listed).
        if (lower.matches("v\\d{1,2}") || lower.matches("\\d{1,2}")) {
            return lower;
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
        return value.matches("(?i)^[0-9a-f]{16,}$") || value.matches("^[0-9]{6,}$");
    }

    private static String allowList(String raw, Set<String> allowed) {
        if (raw == null || raw.isBlank() || isForbiddenLabelValue(raw)) {
            return UNKNOWN;
        }
        String key = raw.trim().toLowerCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
        return allowed.contains(key) ? key : UNKNOWN;
    }
}
