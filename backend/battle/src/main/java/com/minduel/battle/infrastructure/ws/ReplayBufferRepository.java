package com.minduel.battle.infrastructure.ws;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import org.springframework.data.redis.core.StringRedisTemplate;

/** Bounded Redis replay buffer; an unavailable or incomplete range requires a REST snapshot. */
public final class ReplayBufferRepository {
    public static final int DEFAULT_MAX_EVENTS_PER_PARTICIPANT = 256;
    public static final Duration DEFAULT_REPLAY_WINDOW = Duration.ofMinutes(30);
    private final RedisListPort redis;
    private final int maxEvents;

    public ReplayBufferRepository(RedisListPort redis) {
        this(redis, DEFAULT_MAX_EVENTS_PER_PARTICIPANT);
    }

    public ReplayBufferRepository(StringRedisTemplate redis) {
        this(springRedis(java.util.Objects.requireNonNull(redis)), DEFAULT_MAX_EVENTS_PER_PARTICIPANT);
    }

    public ReplayBufferRepository(RedisListPort redis, int maxEvents) {
        this.redis = java.util.Objects.requireNonNull(redis);
        if (maxEvents < 1 || maxEvents > 4096) throw new IllegalArgumentException("Bounded replay size required");
        this.maxEvents = maxEvents;
    }

    public void append(UUID battleId, UUID participantId, long sequence, String schemaVersion, String json) {
        if (battleId == null || participantId == null || sequence < 0 || schemaVersion == null || json == null)
            throw new IllegalArgumentException("Valid recipient replay event required");
        String key = key(battleId, participantId);
        redis.appendAndTrim(key, encode(new StoredEvent(sequence, schemaVersion, json)), maxEvents);
        redis.expire(key, DEFAULT_REPLAY_WINDOW);
    }

    public ReplayResult replayAfter(
            UUID battleId, UUID participantId, long acknowledgedSequence, String schemaVersion) {
        if (battleId == null || participantId == null || acknowledgedSequence < -1 || schemaVersion == null)
            throw new IllegalArgumentException("Valid replay cursor required");
        List<String> encoded;
        try {
            encoded = redis.readAll(key(battleId, participantId));
        } catch (RuntimeException unavailable) {
            return ReplayResult.snapshotRequired(SnapshotReason.REDIS_UNAVAILABLE);
        }
        if (encoded == null || encoded.isEmpty()) return ReplayResult.snapshotRequired(SnapshotReason.BUFFER_EMPTY);
        List<StoredEvent> events = encoded.stream()
                .map(ReplayBufferRepository::decode)
                .filter(event -> event.sequence() > acknowledgedSequence)
                .toList();
        if (events.isEmpty()) return ReplayResult.replay(List.of());
        if (!events.stream().allMatch(event -> schemaVersion.equals(event.schemaVersion())))
            return ReplayResult.snapshotRequired(SnapshotReason.SCHEMA_VERSION_MISMATCH);
        long expected = acknowledgedSequence + 1;
        for (StoredEvent event : events) {
            if (event.sequence() != expected++) return ReplayResult.snapshotRequired(SnapshotReason.SEQUENCE_GAP);
        }
        return ReplayResult.replay(events);
    }

    private static String key(UUID battleId, UUID participantId) {
        return "minduel:ws:replay:" + battleId + ":" + participantId;
    }

    private static RedisListPort springRedis(StringRedisTemplate template) {
        return new RedisListPort() {
            @Override
            public void appendAndTrim(String key, String value, int maximumEntries) {
                template.opsForList().rightPush(key, value);
                template.opsForList().trim(key, -maximumEntries, -1);
            }

            @Override
            public List<String> readAll(String key) {
                List<String> values = template.opsForList().range(key, 0, -1);
                return values == null ? List.of() : values;
            }

            @Override
            public void expire(String key, Duration ttl) {
                template.expire(key, ttl);
            }
        };
    }

    private static String encode(StoredEvent event) {
        return event.sequence() + ":" + event.schemaVersion() + ":"
                + Base64.getEncoder().encodeToString(event.json().getBytes(StandardCharsets.UTF_8));
    }

    private static StoredEvent decode(String value) {
        String[] fields = value.split(":", 3);
        if (fields.length != 3) throw new IllegalStateException("Corrupt replay event");
        return new StoredEvent(
                Long.parseLong(fields[0]),
                fields[1],
                new String(Base64.getDecoder().decode(fields[2]), StandardCharsets.UTF_8));
    }

    public record StoredEvent(long sequence, String schemaVersion, String json) {}

    public record ReplayResult(Mode mode, List<StoredEvent> events, SnapshotReason snapshotReason) {
        public ReplayResult {
            events = List.copyOf(events);
        }

        public static ReplayResult replay(List<StoredEvent> events) {
            return new ReplayResult(Mode.REPLAY, events, null);
        }

        public static ReplayResult snapshotRequired(SnapshotReason reason) {
            return new ReplayResult(Mode.REST_SNAPSHOT_REQUIRED, List.of(), reason);
        }
    }

    public enum Mode {
        REPLAY,
        REST_SNAPSHOT_REQUIRED
    }

    public enum SnapshotReason {
        REDIS_UNAVAILABLE,
        BUFFER_EMPTY,
        SCHEMA_VERSION_MISMATCH,
        SEQUENCE_GAP
    }

    public interface RedisListPort {
        void appendAndTrim(String key, String value, int maximumEntries);

        default void expire(String key, Duration ttl) {}

        List<String> readAll(String key);
    }
}
