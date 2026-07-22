package com.minduel.matchmaking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.common.redis.RedisKeys;
import com.minduel.matchmaking.infrastructure.redis.AtomicReservationCommand;
import com.minduel.matchmaking.infrastructure.redis.AtomicReservationResult;
import com.minduel.matchmaking.infrastructure.redis.AtomicReservationScript;
import com.minduel.matchmaking.infrastructure.redis.InMemoryAtomicReservationRedis;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/**
 * Atomic reservation under heavy concurrency (KB §11.6): 10,000 racing attempts must never double
 * reserve an account.
 */
final class AtomicReservationConcurrencyTest {

    private static final int RACING_ATTEMPTS = 10_000;
    private static final int ACCOUNT_POOL = 200;

    @Test
    void tenThousandRacingAttemptsNeverDoubleReserveAnAccount() throws Exception {
        InMemoryAtomicReservationRedis redis = new InMemoryAtomicReservationRedis();
        AtomicReservationScript script = new AtomicReservationScript(redis);

        List<UUID> accounts = new ArrayList<>(ACCOUNT_POOL);
        for (int i = 0; i < ACCOUNT_POOL; i++) {
            accounts.add(UUID.fromString(String.format("00000000-0000-4000-8000-%012x", i)));
        }

        String queueKey = RedisKeys.queue("en", "random", "random", "v1");
        String eligibilityKey = "eligibility:shared-race";
        String eligibility = "eligible";

        for (UUID account : accounts) {
            String live = RedisKeys.liveContextValue("QUEUE", account);
            redis.seedQueueMember(
                    queueKey,
                    account.toString(),
                    RedisKeys.queueMember(account),
                    RedisKeys.accountLiveContext(account),
                    live,
                    eligibilityKey,
                    eligibility);
        }

        ExecutorService pool = Executors.newFixedThreadPool(128);
        AtomicInteger successes = new AtomicInteger();
        ConcurrentHashMap<UUID, UUID> accountToMatch = new ConcurrentHashMap<>();
        List<Callable<AtomicReservationResult>> tasks = new ArrayList<>(RACING_ATTEMPTS);

        for (int i = 0; i < RACING_ATTEMPTS; i++) {
            final int idx = i;
            tasks.add(() -> {
                UUID a = accounts.get(idx % ACCOUNT_POOL);
                UUID b = accounts.get((idx + 1 + (idx % 11)) % ACCOUNT_POOL);
                if (a.equals(b)) {
                    b = accounts.get((idx + 5) % ACCOUNT_POOL);
                }
                UUID left = a.compareTo(b) < 0 ? a : b;
                UUID right = a.compareTo(b) < 0 ? b : a;
                UUID matchId =
                        UUID.fromString(String.format("20000000-0000-4000-8000-%012x", idx));
                String liveLeft = RedisKeys.liveContextValue("QUEUE", left);
                String liveRight = RedisKeys.liveContextValue("QUEUE", right);
                AtomicReservationCommand cmd = new AtomicReservationCommand(
                        queueKey,
                        RedisKeys.queueMember(left),
                        RedisKeys.queueMember(right),
                        RedisKeys.accountLiveContext(left),
                        RedisKeys.accountLiveContext(right),
                        RedisKeys.reservation(matchId),
                        eligibilityKey,
                        left,
                        right,
                        queueKey,
                        liveLeft,
                        liveRight,
                        eligibility,
                        matchId,
                        Integer.toString(idx),
                        System.currentTimeMillis() + 20_000L,
                        Duration.ofSeconds(30),
                        Duration.ofSeconds(30),
                        "PENDING,PENDING");
                AtomicReservationResult result = script.execute(cmd);
                if (result.isSuccess()) {
                    successes.incrementAndGet();
                    UUID prevA = accountToMatch.putIfAbsent(left, result.matchId());
                    UUID prevB = accountToMatch.putIfAbsent(right, result.matchId());
                    assertTrue(prevA == null, "account reserved twice: " + left);
                    assertTrue(prevB == null, "account reserved twice: " + right);
                }
                return result;
            });
        }

        List<Future<AtomicReservationResult>> futures = pool.invokeAll(tasks);
        pool.shutdown();
        assertTrue(pool.awaitTermination(5, TimeUnit.MINUTES));
        for (Future<AtomicReservationResult> future : futures) {
            future.get();
        }

        assertTrue(successes.get() > 0, "expected at least one successful reservation");
        assertTrue(
                successes.get() <= ACCOUNT_POOL / 2,
                "cannot reserve more pairs than accounts allow: " + successes.get());

        Set<String> seen = new HashSet<>();
        for (InMemoryAtomicReservationRedis.ReservationRecord record : redis.reservations()) {
            assertTrue(seen.add(record.accountA()), "double reserve " + record.accountA());
            assertTrue(seen.add(record.accountB()), "double reserve " + record.accountB());
        }
        assertEquals(successes.get(), redis.reservations().size());
        assertEquals(seen.size(), redis.reservedAccountsSnapshot().size());
        assertEquals(successes.get() * 2, seen.size());
    }
}
