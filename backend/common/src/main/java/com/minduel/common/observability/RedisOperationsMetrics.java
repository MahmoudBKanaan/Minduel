package com.minduel.common.observability;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Cardinality and privacy policy for {@code redis.operations} (KB NFR-016 / NFR-037 §29).
 *
 * <p>Allowed labels only: {@code command_family}, {@code result}, {@code latency} (bucketed). Account
 * IDs, vectors, aliases, report notes, tokens, Redis keys and other high-cardinality private values
 * are rejected. Raw Redis key names and millisecond latency are never used as labels.
 */
public final class RedisOperationsMetrics {
    public static final String METRIC_NAME = "redis.operations";

    public static final String LABEL_COMMAND_FAMILY = "command_family";
    public static final String LABEL_RESULT = "result";
    /** Latency <em>bucket</em>, not raw duration. */
    public static final String LABEL_LATENCY = "latency";

    public static final Set<String> ALLOWED_LABELS = Set.of(LABEL_COMMAND_FAMILY, LABEL_RESULT, LABEL_LATENCY);

    public static final String UNKNOWN = "unknown";

    private static final Set<String> COMMAND_FAMILIES = Set.of(
            "STRING",
            "HASH",
            "LIST",
            "SET",
            "ZSET",
            "SCRIPT",
            "KEY",
            "PUBSUB",
            "STREAM",
            "CONNECTION",
            "TRANSACTION",
            "SERVER",
            "UNKNOWN");

    private static final Set<String> RESULTS = Set.of("SUCCESS", "ERROR", "TIMEOUT", "NIL", "BUSY", "UNKNOWN");

    private static final Pattern UUID =
            Pattern.compile("(?i)[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    private static final Pattern FORBIDDEN =
            Pattern.compile("(?i).*(token|bearer|authorization|affinity[_-]?vector|raw[_-]?vector|report[_-]?note|"
                    + "moderator[_-]?note|alias\\s*[=:]|account[_-]?id\\s*[=:]|user[_-]?id\\s*[=:]|"
                    + "redis[_-]?key|session[_-]?key|minduel:).*");

    private RedisOperationsMetrics() {}

    public static boolean isAllowedLabel(String label) {
        return label != null && ALLOWED_LABELS.contains(label);
    }

    /**
     * Maps a Redis command name (e.g. {@code HGET}, {@code EVAL}) to a low-cardinality command
     * family. Never accepts key material.
     */
    public static String commandFamily(String commandOrFamily) {
        if (commandOrFamily == null || commandOrFamily.isBlank() || isForbiddenLabelValue(commandOrFamily)) {
            return UNKNOWN;
        }
        String key = commandOrFamily
                .trim()
                .toUpperCase(Locale.ROOT)
                .replace('-', '_')
                .replace(' ', '_');
        if (COMMAND_FAMILIES.contains(key)) {
            return key;
        }
        // Map common Redis commands to families.
        return switch (key) {
            case "GET",
                    "SET",
                    "MGET",
                    "MSET",
                    "INCR",
                    "DECR",
                    "INCRBY",
                    "DECRBY",
                    "APPEND",
                    "STRLEN",
                    "SETNX",
                    "SETEX",
                    "GETSET" -> "STRING";
            case "HGET", "HSET", "HMGET", "HMSET", "HDEL", "HGETALL", "HINCRBY", "HEXISTS", "HLEN", "HKEYS", "HVALS" ->
                "HASH";
            case "LPUSH", "RPUSH", "LPOP", "RPOP", "LRANGE", "LLEN", "LTRIM", "LINDEX", "LSET" -> "LIST";
            case "SADD", "SREM", "SMEMBERS", "SISMEMBER", "SCARD", "SUNION", "SINTER", "SDIFF" -> "SET";
            case "ZADD", "ZREM", "ZRANGE", "ZREVRANGE", "ZSCORE", "ZCARD", "ZINCRBY", "ZRANK" -> "ZSET";
            case "EVAL", "EVALSHA", "SCRIPT" -> "SCRIPT";
            case "DEL", "EXISTS", "EXPIRE", "PEXPIRE", "TTL", "PTTL", "TYPE", "RENAME", "KEYS", "SCAN" -> "KEY";
            case "PUBLISH", "SUBSCRIBE", "PSUBSCRIBE", "UNSUBSCRIBE" -> "PUBSUB";
            case "XADD", "XREAD", "XRANGE", "XGROUP", "XACK" -> "STREAM";
            case "PING", "AUTH", "SELECT", "ECHO", "QUIT" -> "CONNECTION";
            case "MULTI", "EXEC", "DISCARD", "WATCH", "UNWATCH" -> "TRANSACTION";
            case "INFO", "CONFIG", "DBSIZE", "FLUSHDB", "TIME" -> "SERVER";
            default -> UNKNOWN;
        };
    }

    public static String result(String raw) {
        if (raw == null || raw.isBlank() || isForbiddenLabelValue(raw)) {
            return UNKNOWN;
        }
        String key = raw.trim().toUpperCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
        if ("OK".equals(key) || "TRUE".equals(key) || "SUCCESS".equals(key)) {
            return "SUCCESS";
        }
        if ("FAIL".equals(key) || "FAILED".equals(key) || "FALSE".equals(key) || "ERROR".equals(key)) {
            return "ERROR";
        }
        if ("TIMED_OUT".equals(key) || "TIMEOUT".equals(key)) {
            return "TIMEOUT";
        }
        if ("NULL".equals(key) || "NIL".equals(key) || "NONE".equals(key)) {
            return "NIL";
        }
        return RESULTS.contains(key) ? key : UNKNOWN;
    }

    public static String result(boolean success) {
        return success ? "SUCCESS" : "ERROR";
    }

    /**
     * Latency buckets:
     *
     * <ul>
     *   <li>{@code lt_1ms}
     *   <li>{@code 1_5ms}
     *   <li>{@code 5_20ms}
     *   <li>{@code 20_50ms}
     *   <li>{@code 50_100ms}
     *   <li>{@code ge_100ms}
     *   <li>{@code unknown}
     * </ul>
     */
    public static String latencyBucket(Long elapsedMillis) {
        if (elapsedMillis == null || elapsedMillis < 0) {
            return UNKNOWN;
        }
        long ms = elapsedMillis;
        if (ms < 1) {
            return "lt_1ms";
        }
        if (ms < 5) {
            return "1_5ms";
        }
        if (ms < 20) {
            return "5_20ms";
        }
        if (ms < 50) {
            return "20_50ms";
        }
        if (ms < 100) {
            return "50_100ms";
        }
        return "ge_100ms";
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
        if (UNKNOWN.equals(value)
                || COMMAND_FAMILIES.contains(value.toUpperCase(Locale.ROOT))
                || RESULTS.contains(value.toUpperCase(Locale.ROOT))
                || value.matches("lt_1ms|1_5ms|5_20ms|20_50ms|50_100ms|ge_100ms")) {
            return false;
        }
        // Raw ms integers and multi-digit counters.
        if (value.matches("^[0-9]+$")) {
            return true;
        }
        return value.matches("(?i)^[0-9a-f]{16,}$");
    }
}
