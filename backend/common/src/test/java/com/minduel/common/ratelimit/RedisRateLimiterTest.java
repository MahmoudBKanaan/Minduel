package com.minduel.common.ratelimit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class RedisRateLimiterTest {

    @Test
    void atomicScriptAllowsUntilLimitThenDenies() {
        InMemoryRateLimitRedis redis = new InMemoryRateLimitRedis();
        RedisRateLimiter limiter = new RedisRateLimiter(redis);

        RateLimitDecision first = limiter.tryAcquire(
                "api-en",
                "a1b2c3d4e5f60718293a4b5c6d7e8f90",
                "join-queue",
                2,
                Duration.ofSeconds(30),
                OperationRisk.HIGH_RISK);
        RateLimitDecision second = limiter.tryAcquire(
                "api-en",
                "a1b2c3d4e5f60718293a4b5c6d7e8f90",
                "join-queue",
                2,
                Duration.ofSeconds(30),
                OperationRisk.HIGH_RISK);
        RateLimitDecision third = limiter.tryAcquire(
                "api-en",
                "a1b2c3d4e5f60718293a4b5c6d7e8f90",
                "join-queue",
                2,
                Duration.ofSeconds(30),
                OperationRisk.HIGH_RISK);

        assertTrue(first.allowed());
        assertTrue(second.allowed());
        assertFalse(third.allowed());
        assertEquals(RedisRateLimiter.SOURCE_REDIS, first.source());
        assertEquals(3, third.currentCount());
        assertFalse(limiter.scriptSha1().isBlank());
    }

    @Test
    void highRiskFailsClosedWhenRedisUnavailable() {
        RateLimitScriptExecutor down = new RateLimitScriptExecutor() {
            @Override
            public String scriptLoad(String scriptBody) {
                throw new RateLimitScriptException("connection refused");
            }

            @Override
            public Object evalSha(String sha1, List<String> keys, List<String> args) {
                throw new RateLimitScriptException("connection refused");
            }

            @Override
            public Object eval(String scriptBody, List<String> keys, List<String> args) {
                throw new RateLimitScriptException("connection refused");
            }
        };
        RedisRateLimiter limiter = new RedisRateLimiter(down);
        RateLimitDecision decision = limiter.tryAcquire(
                "api-en",
                "a1b2c3d4e5f60718293a4b5c6d7e8f90",
                "submit-score",
                10,
                Duration.ofSeconds(10),
                OperationRisk.HIGH_RISK);
        assertFalse(decision.allowed());
        assertEquals(RedisRateLimiter.SOURCE_FAIL_CLOSED, decision.source());
    }

    @Test
    void lowRiskReadUsesBoundedLocalFallbackWhenRedisUnavailable() {
        RateLimitScriptExecutor down = new RateLimitScriptExecutor() {
            @Override
            public String scriptLoad(String scriptBody) {
                throw new RateLimitScriptException("redis down");
            }

            @Override
            public Object evalSha(String sha1, List<String> keys, List<String> args) {
                throw new RateLimitScriptException("redis down");
            }

            @Override
            public Object eval(String scriptBody, List<String> keys, List<String> args) {
                throw new RateLimitScriptException("redis down");
            }
        };
        RedisRateLimiter limiter = new RedisRateLimiter(down);
        String hash = "a1b2c3d4e5f60718293a4b5c6d7e8f90";
        RateLimitDecision a =
                limiter.tryAcquire("api-en", hash, "status", 2, Duration.ofSeconds(60), OperationRisk.LOW_RISK_READ);
        RateLimitDecision b =
                limiter.tryAcquire("api-en", hash, "status", 2, Duration.ofSeconds(60), OperationRisk.LOW_RISK_READ);
        RateLimitDecision c =
                limiter.tryAcquire("api-en", hash, "status", 2, Duration.ofSeconds(60), OperationRisk.LOW_RISK_READ);

        assertTrue(a.allowed());
        assertTrue(b.allowed());
        assertFalse(c.allowed());
        assertEquals(RedisRateLimiter.SOURCE_LOCAL_FALLBACK, a.source());
        assertEquals(RedisRateLimiter.SOURCE_LOCAL_FALLBACK, c.source());
        assertTrue(RedisRateLimiter.LOCAL_FALLBACK_MAX_KEYS > 0);
    }

    /** Minimal counter/TTL double for the rate-limit Lua semantics. */
    static final class InMemoryRateLimitRedis implements RateLimitScriptExecutor {
        private final Map<String, String> scripts = new ConcurrentHashMap<>();
        private final Map<String, AtomicInteger> counters = new ConcurrentHashMap<>();

        @Override
        public String scriptLoad(String scriptBody) {
            String sha = RedisRateLimiter.sha1Hex(scriptBody);
            scripts.put(sha, scriptBody);
            return sha;
        }

        @Override
        public Object evalSha(String sha1, List<String> keys, List<String> args) {
            if (!scripts.containsKey(sha1)) {
                throw new RateLimitScriptException("NOSCRIPT No matching script");
            }
            return eval(scripts.get(sha1), keys, args);
        }

        @Override
        public Object eval(String scriptBody, List<String> keys, List<String> args) {
            String key = keys.get(0);
            int limit = Integer.parseInt(args.get(0));
            int count = counters.computeIfAbsent(key, k -> new AtomicInteger()).incrementAndGet();
            if (count > limit) {
                return List.of(0, count);
            }
            return List.of(1, count);
        }
    }
}
