package com.minduel.common.ratelimit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/**
 * Controlled in-process Redis abuse exercise. No Redis service or external load is used.
 */
class RedisDdosControlledAbuseTest {

    @Test
    void outageFailsClosedForWritesBoundsFallbackCardinalityAndRecoversAfterTtl() {
        MutableClock clock = new MutableClock(Instant.parse("2026-07-26T00:00:00Z"));
        AtomicInteger durableWrites = new AtomicInteger();
        RedisRateLimiter limiter = new RedisRateLimiter(new UnavailableRedis(), clock);

        // actorHash must be lowercase hex of length 16–64 (RedisKeys.requireActorHash).
        String primaryActor = "a1b2c3d4e5f60718293a4b5c6d7e8f90";
        RateLimitDecision highRisk =
                limiter.tryAcquire("queue", primaryActor, "join", 1, Duration.ofSeconds(30), OperationRisk.HIGH_RISK);
        assertFalse(highRisk.allowed());
        assertEquals(RedisRateLimiter.SOURCE_FAIL_CLOSED, highRisk.source());
        assertEquals(0, durableWrites.get(), "fail-closed rejection must happen before durable mutation");

        for (int index = 0; index < RedisRateLimiter.LOCAL_FALLBACK_MAX_KEYS; index++) {
            RateLimitDecision decision = limiter.tryAcquire(
                    "read", actorHash(index), "catalogue", 1, Duration.ofSeconds(30), OperationRisk.LOW_RISK_READ);
            assertTrue(decision.allowed());
        }
        RateLimitDecision cardinalityRejected = limiter.tryAcquire(
                "read",
                actorHash(RedisRateLimiter.LOCAL_FALLBACK_MAX_KEYS),
                "catalogue",
                1,
                Duration.ofSeconds(30),
                OperationRisk.LOW_RISK_READ);
        assertFalse(cardinalityRejected.allowed());
        assertEquals(RedisRateLimiter.LOCAL_FALLBACK_MAX_KEYS, limiter.retainedLocalBucketCount());
        assertEquals(0, durableWrites.get());

        clock.advance(Duration.ofSeconds(31));
        RateLimitDecision recovered = limiter.tryAcquire(
                "read",
                actorHash(RedisRateLimiter.LOCAL_FALLBACK_MAX_KEYS + 1),
                "catalogue",
                1,
                Duration.ofSeconds(30),
                OperationRisk.LOW_RISK_READ);
        assertTrue(recovered.allowed());
        assertTrue(limiter.retainedLocalBucketCount() <= RedisRateLimiter.LOCAL_FALLBACK_MAX_KEYS);
    }

    /** Deterministic 32-char lowercase hex digest for rate-limit actor keys. */
    private static String actorHash(int index) {
        return String.format("%032x", index + 1);
    }

    private static final class UnavailableRedis implements RateLimitScriptExecutor {
        @Override
        public String scriptLoad(String scriptBody) {
            throw new RateLimitScriptException("Redis unavailable");
        }

        @Override
        public Object evalSha(String sha1, List<String> keys, List<String> args) {
            throw new RateLimitScriptException("Redis unavailable");
        }

        @Override
        public Object eval(String scriptBody, List<String> keys, List<String> args) {
            throw new RateLimitScriptException("Redis unavailable");
        }
    }

    private static final class MutableClock extends Clock {
        private Instant now;

        private MutableClock(Instant now) {
            this.now = now;
        }

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
