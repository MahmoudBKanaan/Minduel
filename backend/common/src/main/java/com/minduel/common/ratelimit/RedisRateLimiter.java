package com.minduel.common.ratelimit;

import com.minduel.common.redis.RedisKeys;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Distributed rate limiter using an atomic Redis script. High-risk operations fail closed when
 * Redis is unavailable; low-risk reads use a bounded local fallback (KB D-031 / §23.4).
 */
public final class RedisRateLimiter {
    public static final String SCRIPT_RESOURCE = "/redis/rate_limit.lua";
    public static final String SOURCE_REDIS = "redis";
    public static final String SOURCE_LOCAL_FALLBACK = "local-fallback";
    public static final String SOURCE_FAIL_CLOSED = "fail-closed";

    /** Maximum distinct local fallback buckets retained at once. */
    public static final int LOCAL_FALLBACK_MAX_KEYS = 10_000;

    private final RateLimitScriptExecutor executor;
    private final String scriptBody;
    private final String scriptSha1;
    private final AtomicReference<String> loadedSha = new AtomicReference<>();
    private final Clock clock;
    private final Map<String, LocalBucket> localBuckets = new ConcurrentHashMap<>();

    public RedisRateLimiter(RateLimitScriptExecutor executor) {
        this(executor, Clock.systemUTC());
    }

    public RedisRateLimiter(RateLimitScriptExecutor executor, Clock clock) {
        this.executor = Objects.requireNonNull(executor, "executor");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.scriptBody = loadClasspathScript();
        this.scriptSha1 = sha1Hex(scriptBody);
    }

    public String scriptSha1() {
        return scriptSha1;
    }

    public RateLimitDecision tryAcquire(
            String scope,
            String actorHash,
            String action,
            int limit,
            Duration window,
            OperationRisk risk) {
        Objects.requireNonNull(risk, "risk");
        if (limit < 1) {
            throw new IllegalArgumentException("limit must be >= 1");
        }
        Duration boundedWindow = RedisKeys.rateTtl(window);
        String key = RedisKeys.rate(scope, actorHash, action);

        try {
            ensureLoaded();
            Object raw = evalWithNoscriptFallback(
                    key, Integer.toString(limit), Long.toString(boundedWindow.toSeconds()));
            return mapRedisResult(raw);
        } catch (RuntimeException ex) {
            if (risk == OperationRisk.HIGH_RISK) {
                return RateLimitDecision.deny(0, SOURCE_FAIL_CLOSED);
            }
            return localFallback(key, limit, boundedWindow);
        }
    }

    private RateLimitDecision localFallback(String key, int limit, Duration window) {
        pruneLocalBucketsIfNeeded();
        Instant now = clock.instant();
        LocalBucket bucket = localBuckets.compute(key, (k, existing) -> {
            if (existing == null || existing.expiresAt.isBefore(now)) {
                return new LocalBucket(new AtomicInteger(0), now.plus(window));
            }
            return existing;
        });
        int count = bucket.counter.incrementAndGet();
        if (count > limit) {
            return RateLimitDecision.deny(count, SOURCE_LOCAL_FALLBACK);
        }
        return RateLimitDecision.allow(count, SOURCE_LOCAL_FALLBACK);
    }

    private void pruneLocalBucketsIfNeeded() {
        if (localBuckets.size() <= LOCAL_FALLBACK_MAX_KEYS) {
            return;
        }
        Instant now = clock.instant();
        localBuckets.entrySet().removeIf(e -> e.getValue().expiresAt.isBefore(now));
        if (localBuckets.size() > LOCAL_FALLBACK_MAX_KEYS) {
            // Hard bound: drop arbitrary excess to prevent unbounded memory.
            int excess = localBuckets.size() - LOCAL_FALLBACK_MAX_KEYS;
            var it = localBuckets.entrySet().iterator();
            while (excess > 0 && it.hasNext()) {
                it.next();
                it.remove();
                excess--;
            }
        }
    }

    private Object evalWithNoscriptFallback(String key, String limit, String windowSec) {
        String sha = loadedSha.get();
        List<String> keys = List.of(key);
        List<String> args = List.of(limit, windowSec);
        try {
            if (sha == null) {
                sha = ensureLoaded();
            }
            return executor.evalSha(sha, keys, args);
        } catch (RateLimitScriptException ex) {
            if (ex.isNoScript()) {
                loadedSha.set(null);
                Object result = executor.eval(scriptBody, keys, args);
                ensureLoaded();
                return result;
            }
            throw ex;
        }
    }

    private String ensureLoaded() {
        String existing = loadedSha.get();
        if (existing != null) {
            return existing;
        }
        String sha = executor.scriptLoad(scriptBody);
        if (sha == null || sha.isBlank()) {
            sha = scriptSha1;
        }
        loadedSha.compareAndSet(null, sha);
        return loadedSha.get();
    }

    private static RateLimitDecision mapRedisResult(Object raw) {
        if (raw instanceof List<?> list && list.size() >= 2) {
            int allowed = Integer.parseInt(String.valueOf(list.get(0)));
            long count = Long.parseLong(String.valueOf(list.get(1)));
            return allowed == 1
                    ? RateLimitDecision.allow(count, SOURCE_REDIS)
                    : RateLimitDecision.deny(count, SOURCE_REDIS);
        }
        throw new RateLimitScriptException("Unexpected rate limit script result: " + raw);
    }

    private static String loadClasspathScript() {
        try (InputStream in = RedisRateLimiter.class.getResourceAsStream(SCRIPT_RESOURCE)) {
            if (in == null) {
                throw new IllegalStateException("Missing classpath resource " + SCRIPT_RESOURCE);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to load " + SCRIPT_RESOURCE, ex);
        }
    }

    static String sha1Hex(String body) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-1");
            byte[] hash = digest.digest(body.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-1 unavailable", ex);
        }
    }

    private static final class LocalBucket {
        private final AtomicInteger counter;
        private final Instant expiresAt;

        private LocalBucket(AtomicInteger counter, Instant expiresAt) {
            this.counter = counter;
            this.expiresAt = expiresAt;
        }
    }
}
