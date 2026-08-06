package com.minduel.config;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.minduel.battle.application.port.BattleCommandIdempotencyPort;
import com.minduel.common.idempotency.IdempotencyService;
import com.minduel.common.idempotency.IdempotencyStore;
import com.minduel.consent.application.RecordConsentResult;
import com.minduel.consent.application.port.ConsentIdempotencyPort;
import com.minduel.matchmaking.application.CancelQueueResult;
import com.minduel.matchmaking.application.port.CancelIdempotencyPort;
import com.minduel.profile.application.port.ProfileIdempotencyPort;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;

/** Distributed Redis idempotency storage for retryable participant mutations. */
@Configuration(proxyBeanMethods = false)
class RedisIdempotencyConfig {
    @Bean
    IdempotencyStore idempotencyStore(StringRedisTemplate redis) {
        return new RedisIdempotencyStore(redis);
    }

    @Bean
    IdempotencyService idempotencyService(IdempotencyStore store) {
        return new IdempotencyService(store);
    }

    @Bean
    RedisRestIdempotencyAdapters restIdempotencyAdapters(StringRedisTemplate redis, ObjectMapper mapper) {
        return new RedisRestIdempotencyAdapters(redis, mapper);
    }
}

final class RedisIdempotencyStore implements IdempotencyStore {
    private static final String TTL_SECONDS = "86400";
    private static final DefaultRedisScript<Long> RESERVE = new DefaultRedisScript<>(
            "local h=redis.call('HGET',KEYS[1],'requestHash'); "
                    + "if not h then redis.call('HSET',KEYS[1],'requestHash',ARGV[1],'complete','0'); "
                    + "redis.call('EXPIRE',KEYS[1],ARGV[2]); return 0 end; "
                    + "if h~=ARGV[1] then return 3 end; "
                    + "if redis.call('HGET',KEYS[1],'complete')=='1' then return 1 else return 2 end",
            Long.class);
    private static final DefaultRedisScript<Long> COMPLETE = new DefaultRedisScript<>(
            "if redis.call('HGET',KEYS[1],'requestHash')~=ARGV[1] then return 0 end; "
                    + "redis.call('HSET',KEYS[1],'responseCode',ARGV[2],'payloadRef',ARGV[3],'complete','1'); "
                    + "redis.call('EXPIRE',KEYS[1],ARGV[4]); return 1",
            Long.class);
    private static final DefaultRedisScript<Long> RELEASE = new DefaultRedisScript<>(
            "if redis.call('HGET',KEYS[1],'requestHash')==ARGV[1] "
                    + "and redis.call('HGET',KEYS[1],'complete')~='1' then return redis.call('DEL',KEYS[1]) end; return 0",
            Long.class);
    private final StringRedisTemplate redis;

    RedisIdempotencyStore(StringRedisTemplate redis) {
        this.redis = redis;
    }

    @Override
    public ReserveResult tryReserve(String storageKey, String requestHash) {
        long result = Optional.ofNullable(redis.execute(RESERVE, List.of(storageKey), requestHash, TTL_SECONDS))
                .orElseThrow(() -> new IllegalStateException("Redis idempotency reservation failed"));
        return switch ((int) result) {
            case 0 -> ReserveResult.reserved();
            case 1 -> ReserveResult.replay(find(storageKey).orElseThrow());
            case 2 -> ReserveResult.inProgress(find(storageKey).orElseThrow());
            case 3 -> ReserveResult.conflict(find(storageKey).orElseThrow());
            default -> throw new IllegalStateException("Unexpected Redis idempotency result");
        };
    }

    @Override
    public void complete(String storageKey, String requestHash, int responseCode, String responsePayloadReference) {
        Long updated = redis.execute(
                COMPLETE,
                List.of(storageKey),
                requestHash,
                Integer.toString(responseCode),
                responsePayloadReference,
                TTL_SECONDS);
        if (!Long.valueOf(1).equals(updated)) {
            throw new IllegalStateException("Idempotency reservation was lost before completion");
        }
    }

    @Override
    public void release(String storageKey, String requestHash) {
        redis.execute(RELEASE, List.of(storageKey), requestHash);
    }

    @Override
    public void expire(String storageKey) {
        redis.delete(storageKey);
    }

    @Override
    public Optional<IdempotentRecord> find(String storageKey) {
        Map<Object, Object> values = redis.opsForHash().entries(storageKey);
        if (values.isEmpty()) {
            return Optional.empty();
        }
        String requestHash = value(values, "requestHash");
        boolean complete = "1".equals(value(values, "complete"));
        String responseCode = value(values, "responseCode");
        return Optional.of(new IdempotentRecord(
                requestHash,
                responseCode == null ? null : Integer.valueOf(responseCode),
                value(values, "payloadRef"),
                complete));
    }

    private static String value(Map<Object, Object> values, String key) {
        Object value = values.get(key);
        return value == null ? null : value.toString();
    }
}

final class RedisRestIdempotencyAdapters
        implements ConsentIdempotencyPort, ProfileIdempotencyPort, CancelIdempotencyPort, BattleCommandIdempotencyPort {
    private static final Duration TTL = Duration.ofHours(24);
    private final StringRedisTemplate redis;
    private final ObjectMapper mapper;

    RedisRestIdempotencyAdapters(StringRedisTemplate redis, ObjectMapper mapper) {
        this.redis = redis;
        this.mapper = mapper;
    }

    @Override
    public Optional<RecordConsentResult> find(UUID accountId, String operation, String idempotencyKey) {
        return read(key("consent:" + operation, accountId, idempotencyKey), RecordConsentResult.class);
    }

    @Override
    public void store(UUID accountId, String operation, String idempotencyKey, RecordConsentResult result) {
        writeOnce(key("consent:" + operation, accountId, idempotencyKey), result);
    }

    @Override
    public <T> Optional<T> find(UUID accountId, String operation, String idempotencyKey, Class<T> type) {
        return read(key("profile:" + operation, accountId, idempotencyKey), type);
    }

    @Override
    public void store(UUID accountId, String operation, String idempotencyKey, Object result) {
        writeOnce(key("profile:" + operation, accountId, idempotencyKey), result);
    }

    @Override
    public Optional<CancelQueueResult> find(UUID accountId, String idempotencyKey) {
        return read(key("queue-cancel", accountId, idempotencyKey), CancelQueueResult.class);
    }

    @Override
    public void save(UUID accountId, String idempotencyKey, CancelQueueResult result) {
        writeOnce(key("queue-cancel", accountId, idempotencyKey), result);
    }

    @Override
    public Optional<String> findResult(UUID principalAccountId, UUID clientCommandId) {
        return Optional.ofNullable(
                redis.opsForValue().get(key("battle-command", principalAccountId, clientCommandId.toString())));
    }

    @Override
    public void putResult(UUID principalAccountId, UUID clientCommandId, String resultToken) {
        redis.opsForValue()
                .setIfAbsent(key("battle-command", principalAccountId, clientCommandId.toString()), resultToken, TTL);
    }

    private <T> Optional<T> read(String key, Class<T> type) {
        String value = redis.opsForValue().get(key);
        if (value == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(mapper.readValue(value, type));
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Stored idempotency response is invalid", exception);
        }
    }

    private void writeOnce(String key, Object value) {
        try {
            redis.opsForValue().setIfAbsent(key, mapper.writeValueAsString(value), TTL);
        } catch (JsonProcessingException exception) {
            throw new IllegalArgumentException("Idempotency response is not serializable", exception);
        }
    }

    private static String key(String operation, UUID accountId, String clientKey) {
        return "rest-idempotency:" + operation + ':' + accountId + ':' + digest(clientKey);
    }

    private static String digest(String value) {
        try {
            return HexFormat.of()
                    .formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 unavailable", exception);
        }
    }
}
