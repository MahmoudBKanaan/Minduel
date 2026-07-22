package com.minduel.common.redis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.common.ratelimit.OperationRisk;
import com.minduel.common.ratelimit.RateLimitDecision;
import com.minduel.common.ratelimit.RateLimitScriptException;
import com.minduel.common.ratelimit.RateLimitScriptExecutor;
import com.minduel.common.ratelimit.RedisRateLimiter;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/**
 * Resilience contracts for Redis-as-ephemeral coordination (KB D-021, §23.4, DR notes):
 * loss, failover, expiration storms, limiter consistency, queue reconstruction — and the invariant
 * that final battle results never depend only on Redis.
 */
class RedisEphemeralResilienceTest {

    @Test
    void redisLossDoesNotDropDurableFinalResultAuthority() {
        DurableResultStore durable = new DurableResultStore();
        EphemeralQueueStore ephemeral = new EphemeralQueueStore();

        UUID battleId = UUID.fromString("11111111-1111-4111-8111-111111111111");
        UUID winner = UUID.fromString("22222222-2222-4222-8222-222222222222");

        // Authoritative result is written to durable store (PostgreSQL stand-in).
        durable.persistFinalResult(battleId, winner, 87);

        // Ephemeral queue/presence can vanish (Redis loss).
        ephemeral.join(RedisKeys.queue("en", "random", "random", "v1"), winner);
        ephemeral.clearAll(); // total Redis loss

        assertTrue(ephemeral.isEmpty());
        assertTrue(durable.hasFinalResult(battleId));
        assertEquals(winner, durable.winnerOf(battleId));
        assertFalse(durable.isRedisBacked());
        assertTrue(
                RedisKeys.BATTLE_REPLAY
                        .contentRule()
                        .toLowerCase()
                        .contains("recipient-neutral"));
        // Policy: replay/cache keys are optional acceleration only.
        assertTrue(RedisKeys.BATTLE_REPLAY.ttlRule().toLowerCase().contains("completion"));
    }

    @Test
    void failoverAndExpirationStormDoNotCreateDurableResultsInRedis() {
        EphemeralQueueStore redisA = new EphemeralQueueStore();
        EphemeralQueueStore redisB = new EphemeralQueueStore(); // failover target
        DurableResultStore durable = new DurableResultStore();

        String partition = RedisKeys.queue("ar", "random", "random", "v1");
        UUID account = UUID.randomUUID();
        redisA.join(partition, account);

        // Failover: reconstruct empty node B (no transfer of final results — none exist in Redis).
        redisA.clearAll();
        assertTrue(redisA.isEmpty());
        assertTrue(redisB.isEmpty());

        // Expiration storm: mass TTL expiry of presence/queue-member style keys.
        for (int i = 0; i < 500; i++) {
            UUID id = UUID.randomUUID();
            redisB.join(partition, id);
            redisB.expireMember(partition, id);
        }
        assertEquals(0, redisB.memberCount(partition));

        // No final results invented from Redis state.
        assertEquals(0, durable.size());
        assertFalse(durable.isRedisBacked());
    }

    @Test
    void limiterRemainsConsistentAcrossRedisThenFailoverToPolicy() {
        FlakyRateLimitRedis flaky = new FlakyRateLimitRedis();
        RedisRateLimiter limiter = new RedisRateLimiter(flaky);
        String hash = "a1b2c3d4e5f60718293a4b5c6d7e8f90";

        RateLimitDecision viaRedis = limiter.tryAcquire(
                "api-en", hash, "join-queue", 5, Duration.ofSeconds(20), OperationRisk.HIGH_RISK);
        assertTrue(viaRedis.allowed());
        assertEquals(RedisRateLimiter.SOURCE_REDIS, viaRedis.source());

        flaky.failNext = true;
        RateLimitDecision highRisk = limiter.tryAcquire(
                "api-en", hash, "join-queue", 5, Duration.ofSeconds(20), OperationRisk.HIGH_RISK);
        assertFalse(highRisk.allowed());
        assertEquals(RedisRateLimiter.SOURCE_FAIL_CLOSED, highRisk.source());

        RateLimitDecision lowRisk = limiter.tryAcquire(
                "api-en", hash, "get-status", 5, Duration.ofSeconds(20), OperationRisk.LOW_RISK_READ);
        assertTrue(lowRisk.allowed());
        assertEquals(RedisRateLimiter.SOURCE_LOCAL_FALLBACK, lowRisk.source());
    }

    @Test
    void queueReconstructionAfterRedisLossUsesRejoinNotRedisOnlyTruth() {
        EphemeralQueueStore ephemeral = new EphemeralQueueStore();
        DurableMatchAudit durableAudit = new DurableMatchAudit();

        String partition = RedisKeys.queue("en", "competition", "random", "v1");
        UUID a = UUID.fromString("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa");
        UUID b = UUID.fromString("bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb");

        ephemeral.join(partition, a);
        ephemeral.join(partition, b);
        // Atomic reserve would also write durable match audit in real system.
        UUID matchId = UUID.fromString("cccccccc-cccc-4ccc-8ccc-cccccccccccc");
        durableAudit.recordReservation(matchId, a, b);

        // Redis expiration storm / loss.
        ephemeral.clearAll();

        // Queue reconstruction: users rejoin; durable audit still holds reservation history.
        ephemeral.join(partition, a);
        ephemeral.join(partition, b);

        assertEquals(2, ephemeral.memberCount(partition));
        assertTrue(durableAudit.hasReservation(matchId));
        assertTrue(durableAudit.containsAccount(matchId, a));
        assertTrue(durableAudit.containsAccount(matchId, b));

        // Final result still absent until PostgreSQL battle finalisation — never Redis-only.
        assertFalse(durableAudit.hasFinalResult(matchId));
    }

    @Test
    void redisKeyPolicyDocumentsEphemeralOnlyFamilies() {
        assertTrue(RedisKeys.QUEUE.ttlRule().toLowerCase().contains("heartbeat"));
        assertTrue(RedisKeys.RESERVATION.ttlRule().contains("30"));
        assertTrue(RedisKeys.RATE.ttlRule().toLowerCase().contains("bounded"));
        assertEquals(RedisKeys.RedisType.COUNTER_SLIDING_WINDOW, RedisKeys.RATE.type());
        // Presence/queue/reservation are ephemeral; no key family claims durable final result.
        assertFalse(RedisKeys.RESERVATION.contentRule().toLowerCase().contains("final result"));
        assertFalse(RedisKeys.BATTLE_REPLAY.contentRule().toLowerCase().contains("sole durable"));
    }

    /** Durable PostgreSQL stand-in for battle finalisation. */
    static final class DurableResultStore {
        private final Map<UUID, UUID> winners = new ConcurrentHashMap<>();
        private final Map<UUID, Integer> scores = new ConcurrentHashMap<>();

        void persistFinalResult(UUID battleId, UUID winner, int score) {
            winners.put(battleId, winner);
            scores.put(battleId, score);
        }

        boolean hasFinalResult(UUID battleId) {
            return winners.containsKey(battleId);
        }

        UUID winnerOf(UUID battleId) {
            return winners.get(battleId);
        }

        int size() {
            return winners.size();
        }

        boolean isRedisBacked() {
            return false;
        }
    }

    /** Durable match audit stand-in (not Redis). */
    static final class DurableMatchAudit {
        private final Map<UUID, List<UUID>> reservations = new ConcurrentHashMap<>();
        private final Map<UUID, UUID> finals = new ConcurrentHashMap<>();

        void recordReservation(UUID matchId, UUID a, UUID b) {
            reservations.put(matchId, List.of(a, b));
        }

        boolean hasReservation(UUID matchId) {
            return reservations.containsKey(matchId);
        }

        boolean containsAccount(UUID matchId, UUID account) {
            return reservations.getOrDefault(matchId, List.of()).contains(account);
        }

        boolean hasFinalResult(UUID matchId) {
            return finals.containsKey(matchId);
        }
    }

    /** Ephemeral queue membership stand-in (Redis). */
    static final class EphemeralQueueStore {
        private final Map<String, List<UUID>> members = new ConcurrentHashMap<>();

        void join(String partition, UUID account) {
            members.computeIfAbsent(partition, k -> new ArrayList<>()).add(account);
        }

        void expireMember(String partition, UUID account) {
            List<UUID> list = members.get(partition);
            if (list != null) {
                list.remove(account);
            }
        }

        void clearAll() {
            members.clear();
        }

        boolean isEmpty() {
            return members.isEmpty() || members.values().stream().allMatch(List::isEmpty);
        }

        int memberCount(String partition) {
            List<UUID> list = members.get(partition);
            return list == null ? 0 : list.size();
        }
    }

    static final class FlakyRateLimitRedis implements RateLimitScriptExecutor {
        private final Map<String, AtomicInteger> counters = new ConcurrentHashMap<>();
        private final Map<String, String> scripts = new ConcurrentHashMap<>();
        volatile boolean failNext;

        @Override
        public String scriptLoad(String scriptBody) {
            if (failNext) {
                throw new RateLimitScriptException("redis failover");
            }
            String sha = RedisRateLimiter.sha1Hex(scriptBody);
            scripts.put(sha, scriptBody);
            return sha;
        }

        @Override
        public Object evalSha(String sha1, List<String> keys, List<String> args) {
            if (failNext) {
                throw new RateLimitScriptException("redis failover");
            }
            return eval(scripts.getOrDefault(sha1, ""), keys, args);
        }

        @Override
        public Object eval(String scriptBody, List<String> keys, List<String> args) {
            if (failNext) {
                throw new RateLimitScriptException("redis failover");
            }
            String key = keys.get(0);
            int limit = Integer.parseInt(args.get(0));
            int count = counters.computeIfAbsent(key, k -> new AtomicInteger()).incrementAndGet();
            return count > limit ? List.of(0, count) : List.of(1, count);
        }
    }
}
