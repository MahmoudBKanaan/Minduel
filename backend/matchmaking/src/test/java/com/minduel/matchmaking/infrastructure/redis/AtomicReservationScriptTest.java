package com.minduel.matchmaking.infrastructure.redis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.common.redis.RedisKeys;
import com.minduel.matchmaking.application.port.AtomicReservationCommand;
import com.minduel.matchmaking.application.port.AtomicReservationResult;
import com.minduel.matchmaking.application.port.AtomicReservationResultCode;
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

class AtomicReservationScriptTest {

    @Test
    void mapsAllDocumentedResultCodes() {
        AtomicReservationScript script = new AtomicReservationScript(new InMemoryAtomicReservationRedis());
        assertEquals(AtomicReservationResultCode.OK, AtomicReservationResultCode.fromReply("OK"));
        assertEquals(
                AtomicReservationResultCode.RESERVATION_EXISTS,
                AtomicReservationResultCode.fromReply("RESERVATION_EXISTS"));
        assertEquals(
                AtomicReservationResultCode.NOT_IN_QUEUE,
                AtomicReservationResultCode.fromReply("ERR NOT_IN_QUEUE extra"));
        assertEquals(
                AtomicReservationResultCode.PARTITION_MISMATCH,
                AtomicReservationResultCode.fromReply("PARTITION_MISMATCH"));
        assertEquals(
                AtomicReservationResultCode.LIVE_CONTEXT_MISMATCH,
                AtomicReservationResultCode.fromReply("LIVE_CONTEXT_MISMATCH"));
        assertEquals(
                AtomicReservationResultCode.ELIGIBILITY_FAILED,
                AtomicReservationResultCode.fromReply("ELIGIBILITY_FAILED"));
        assertEquals(AtomicReservationResultCode.INVALID_ARGS, AtomicReservationResultCode.fromReply("INVALID_ARGS"));
        assertEquals(AtomicReservationResultCode.UNKNOWN, AtomicReservationResultCode.fromReply("WAT"));

        AtomicReservationResult ok = script.mapResult(List.of("OK", "11111111-1111-4111-8111-111111111111", "1"));
        assertTrue(ok.isSuccess());
        assertEquals(UUID.fromString("11111111-1111-4111-8111-111111111111"), ok.matchId());

        assertEquals(
                AtomicReservationResultCode.NOT_IN_QUEUE,
                script.mapResult(List.of("NOT_IN_QUEUE")).code());
        assertFalse(script.scriptSha1().isBlank());
        assertTrue(script.scriptBody().contains("RESERVATION:"));
    }

    @Test
    void loadsByShaPassesExplicitKeysAndArgsAndSucceedsOnce() {
        InMemoryAtomicReservationRedis redis = new InMemoryAtomicReservationRedis();
        AtomicReservationScript script = new AtomicReservationScript(redis);

        UUID accountA = UUID.fromString("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa");
        UUID accountB = UUID.fromString("bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb");
        UUID matchId = UUID.fromString("cccccccc-cccc-4ccc-8ccc-cccccccccccc");
        String queueKey = RedisKeys.queue("en", "random", "random", "v1");
        String eligibilityKey = "eligibility:" + matchId;
        String eligibility = "ok-token";
        String liveA = RedisKeys.liveContextValue("QUEUE", UUID.randomUUID());
        String liveB = RedisKeys.liveContextValue("QUEUE", UUID.randomUUID());

        redis.seedQueueMember(
                queueKey,
                accountA.toString(),
                RedisKeys.queueMember(accountA),
                RedisKeys.accountLiveContext(accountA),
                liveA,
                eligibilityKey,
                eligibility);
        redis.seedQueueMember(
                queueKey,
                accountB.toString(),
                RedisKeys.queueMember(accountB),
                RedisKeys.accountLiveContext(accountB),
                liveB,
                eligibilityKey,
                eligibility);

        AtomicReservationCommand command =
                command(queueKey, accountA, accountB, matchId, liveA, liveB, eligibilityKey, eligibility, "1");
        AtomicReservationResult first = script.execute(command);
        assertTrue(first.isSuccess());
        assertEquals(matchId, first.matchId());
        assertEquals("1", first.leaseVersion());

        AtomicReservationResult second = script.execute(command(
                queueKey, accountA, accountB, UUID.randomUUID(), liveA, liveB, eligibilityKey, eligibility, "2"));
        assertFalse(second.isSuccess());
        assertEquals(AtomicReservationResultCode.NOT_IN_QUEUE, second.code());
    }

    /**
     * Runs 1,000 concurrent competing reservations and proves no account is reserved twice (KB
     * §11.6 atomicity).
     */
    @Test
    void oneThousandConcurrentCompetingReservationsNeverDoubleReserveAnAccount() throws Exception {
        InMemoryAtomicReservationRedis redis = new InMemoryAtomicReservationRedis();
        AtomicReservationScript script = new AtomicReservationScript(redis);

        int pairAttempts = 1000;
        // Overlapping pool: 100 accounts, many concurrent pairings share members.
        int accountCount = 100;
        List<UUID> accounts = new ArrayList<>(accountCount);
        for (int i = 0; i < accountCount; i++) {
            accounts.add(UUID.fromString(String.format("00000000-0000-4000-8000-%012x", i)));
        }

        String queueKey = RedisKeys.queue("en", "random", "random", "v1");
        String eligibilityKey = "eligibility:shared";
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

        ExecutorService pool = Executors.newFixedThreadPool(64);
        AtomicInteger successes = new AtomicInteger();
        ConcurrentHashMap<UUID, UUID> accountToMatch = new ConcurrentHashMap<>();
        List<Callable<AtomicReservationResult>> tasks = new ArrayList<>(pairAttempts);

        for (int i = 0; i < pairAttempts; i++) {
            final int idx = i;
            tasks.add(() -> {
                UUID a = accounts.get(idx % accountCount);
                UUID b = accounts.get((idx + 1 + (idx % 7)) % accountCount);
                if (a.equals(b)) {
                    b = accounts.get((idx + 3) % accountCount);
                }
                // Ordered pair identity for keys.
                UUID left = a.compareTo(b) < 0 ? a : b;
                UUID right = a.compareTo(b) < 0 ? b : a;
                UUID matchId = UUID.fromString(String.format("10000000-0000-4000-8000-%012x", idx));
                String liveLeft = RedisKeys.liveContextValue("QUEUE", left);
                String liveRight = RedisKeys.liveContextValue("QUEUE", right);
                AtomicReservationCommand cmd = command(
                        queueKey,
                        left,
                        right,
                        matchId,
                        liveLeft,
                        liveRight,
                        eligibilityKey,
                        eligibility,
                        Integer.toString(idx));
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
        assertTrue(pool.awaitTermination(2, TimeUnit.MINUTES));

        for (Future<AtomicReservationResult> future : futures) {
            future.get();
        }

        assertTrue(successes.get() > 0, "expected at least one successful reservation");
        assertTrue(successes.get() <= accountCount / 2, "cannot reserve more pairs than accounts allow");

        // No account appears in more than one successful reservation record.
        Set<String> seen = new HashSet<>();
        for (InMemoryAtomicReservationRedis.ReservationRecord record : redis.reservations()) {
            assertTrue(seen.add(record.accountA()), "double reserve " + record.accountA());
            assertTrue(seen.add(record.accountB()), "double reserve " + record.accountB());
        }
        assertEquals(successes.get(), redis.reservations().size());
        assertEquals(seen.size(), redis.reservedAccountsSnapshot().size());
    }

    private static AtomicReservationCommand command(
            String queueKey,
            UUID accountA,
            UUID accountB,
            UUID matchId,
            String liveA,
            String liveB,
            String eligibilityKey,
            String eligibility,
            String leaseVersion) {
        return new AtomicReservationCommand(
                queueKey,
                RedisKeys.queueMember(accountA),
                RedisKeys.queueMember(accountB),
                RedisKeys.accountLiveContext(accountA),
                RedisKeys.accountLiveContext(accountB),
                RedisKeys.reservation(matchId),
                eligibilityKey,
                accountA,
                accountB,
                queueKey,
                liveA,
                liveB,
                eligibility,
                matchId,
                leaseVersion,
                System.currentTimeMillis() + 30_000L,
                RedisKeys.reservationTtl(),
                Duration.ofSeconds(45),
                "{}");
    }
}
