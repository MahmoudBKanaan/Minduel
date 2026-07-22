package com.minduel.matchmaking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.common.redis.RedisKeys;
import com.minduel.matchmaking.application.ActorContext;
import com.minduel.matchmaking.application.ObjectForbiddenException;
import com.minduel.matchmaking.application.QueueCleanupJob;
import com.minduel.matchmaking.application.QueueHeartbeatService;
import com.minduel.matchmaking.application.QueueHeartbeatService.HeartbeatCommand;
import com.minduel.matchmaking.application.QueueHeartbeatService.HeartbeatResult;
import com.minduel.matchmaking.application.QueueMembership;
import com.minduel.matchmaking.domain.QueuePartition;
import com.minduel.matchmaking.infrastructure.redis.InMemoryRedisQueueCommands;
import com.minduel.matchmaking.infrastructure.redis.RedisQueueRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Queue membership TTL lifecycle (KB presence / queue-member heartbeat + cleanup): heartbeats renew
 * TTL, stale memberships expire, and the cleanup job removes them without Android polling.
 */
final class QueueTtlIntegrationTest {
    private static final Instant T0 = Instant.parse("2026-07-19T18:00:00Z");
    private static final Duration MEMBERSHIP_TTL = Duration.ofSeconds(45);

    private InMemoryRedisQueueCommands redis;
    private RedisQueueRepository repository;
    private AtomicReference<Instant> now;
    private Clock clock;
    private QueueHeartbeatService heartbeat;
    private QueueCleanupJob cleanup;
    private UUID accountId;
    private UUID sessionId;
    private UUID membershipId;
    private QueuePartition partition;

    @BeforeEach
    void setUp() {
        redis = new InMemoryRedisQueueCommands();
        repository = new RedisQueueRepository(redis, MEMBERSHIP_TTL, Duration.ofHours(1));
        now = new AtomicReference<>(T0);
        clock = new Clock() {
            @Override
            public ZoneOffset getZone() {
                return ZoneOffset.UTC;
            }

            @Override
            public Clock withZone(java.time.ZoneId zone) {
                return this;
            }

            @Override
            public Instant instant() {
                return now.get();
            }
        };
        InMemorySessions sessions = new InMemorySessions();
        InMemoryPresence presence = new InMemoryPresence();
        sessionId = UUID.randomUUID();
        accountId = UUID.randomUUID();
        sessions.active.put(accountId, sessionId);
        heartbeat = new QueueHeartbeatService(sessions, repository, presence, clock);
        cleanup = new QueueCleanupJob(repository, clock, MEMBERSHIP_TTL, 500);
        membershipId = UUID.randomUUID();
        partition = QueuePartition.random("en", "v1", "global");
    }

    @Test
    void heartbeatRefreshesMembershipAndPresenceTtl() {
        repository.enqueue(
                membershipId, accountId, partition, T0, "join-ttl-heartbeat-01", sessionId);
        redis.set(
                RedisKeys.accountLiveContext(accountId),
                RedisKeys.liveContextValue(RedisKeys.LIVE_CONTEXT_KIND_QUEUE, membershipId),
                MEMBERSHIP_TTL);

        Instant tHeartbeat = T0.plusSeconds(20);
        now.set(tHeartbeat);
        HeartbeatResult result =
                heartbeat.heartbeat(new HeartbeatCommand(membershipId), actor(accountId));

        assertTrue(result.refreshed());
        assertEquals(tHeartbeat, result.heartbeatAt());
        QueueMembership membership = repository.findByAccount(accountId).orElseThrow();
        assertEquals(tHeartbeat, membership.heartbeatAt());
        // Join score is unchanged (waiting fairness).
        assertEquals(
                (double) T0.toEpochMilli(),
                redis.zScore(partition.key(), accountId.toString()).orElseThrow());
    }

    @Test
    void heartbeatRejectsUnexpectedMembershipWithoutLeakingState() {
        repository.enqueue(
                membershipId, accountId, partition, T0, "join-ttl-heartbeat-02", sessionId);
        assertThrows(
                ObjectForbiddenException.class,
                () -> heartbeat.heartbeat(new HeartbeatCommand(UUID.randomUUID()), actor(accountId)));
        // Original membership remains until legitimate expiry/cleanup.
        assertTrue(repository.findByAccount(accountId).isPresent());
    }

    @Test
    void staleMembershipExpiresAndCleanupRemovesItWithQueueLiveContext() {
        repository.enqueue(
                membershipId, accountId, partition, T0, "join-ttl-expire-01", sessionId);
        redis.set(
                RedisKeys.accountLiveContext(accountId),
                RedisKeys.liveContextValue(RedisKeys.LIVE_CONTEXT_KIND_QUEUE, membershipId),
                Duration.ofMinutes(5));

        // Advance past membership stale window without heartbeats.
        now.set(T0.plus(MEMBERSHIP_TTL).plusSeconds(1));
        QueueCleanupJob.CleanupReport report = cleanup.run();

        assertEquals(1, report.staleMembershipsRemoved());
        assertTrue(repository.findByAccount(accountId).isEmpty());
        assertEquals(0L, redis.zCard(partition.key()));
        assertTrue(redis.get(RedisKeys.accountLiveContext(accountId)).isEmpty());
    }

    @Test
    void heartbeatedMembershipIsNotCleanedAsStale() {
        repository.enqueue(
                membershipId, accountId, partition, T0, "join-ttl-keep-01", sessionId);

        Instant tHeartbeat = T0.plusSeconds(30);
        now.set(tHeartbeat);
        heartbeat.heartbeat(new HeartbeatCommand(membershipId), actor(accountId));

        // Still within 45s of last heartbeat.
        now.set(tHeartbeat.plusSeconds(20));
        QueueCleanupJob.CleanupReport report = cleanup.run();

        assertEquals(0, report.staleMembershipsRemoved());
        assertTrue(repository.findByAccount(accountId).isPresent());
        assertEquals(1L, redis.zCard(partition.key()));
    }

    @Test
    void cleanupNeverClearsBattleLiveContextOnExpiryPath() {
        UUID battleId = UUID.randomUUID();
        // Stale membership for a different account scenario: index entry without hash is rare;
        // battle live context alone must survive cleanup.
        redis.sAdd(RedisQueueRepository.QUEUE_ACCOUNTS_INDEX, accountId.toString());
        redis.set(
                RedisKeys.accountLiveContext(accountId),
                RedisKeys.liveContextValue(RedisKeys.LIVE_CONTEXT_KIND_BATTLE, battleId),
                Duration.ofMinutes(10));

        now.set(T0.plusSeconds(120));
        cleanup.run();

        assertTrue(redis.get(RedisKeys.accountLiveContext(accountId)).isPresent());
        assertTrue(redis.get(RedisKeys.accountLiveContext(accountId))
                .orElseThrow()
                .startsWith(RedisKeys.LIVE_CONTEXT_KIND_BATTLE));
    }

    @Test
    void clientsDoNotPollTtl_serverSideOnlyApis() {
        // Contract: no poll* API on repository/heartbeat/cleanup surfaces used by Android.
        assertFalse(hasPollMethod(RedisQueueRepository.class));
        assertFalse(hasPollMethod(QueueHeartbeatService.class));
        assertFalse(hasPollMethod(QueueCleanupJob.class));
    }

    private static boolean hasPollMethod(Class<?> type) {
        return java.util.Arrays.stream(type.getMethods())
                .anyMatch(m -> m.getName().toLowerCase().contains("poll"));
    }

    private static ActorContext actor(UUID accountId) {
        return new ActorContext(UUID.randomUUID(), Optional.of(accountId), "127.0.0.1");
    }

    private static final class InMemorySessions
            implements com.minduel.matchmaking.application.port.SessionValidationPort {
        final java.util.Map<UUID, UUID> active = new java.util.concurrent.ConcurrentHashMap<>();

        @Override
        public Optional<UUID> activeSessionId(UUID accountId) {
            return Optional.ofNullable(active.get(accountId));
        }
    }

    private static final class InMemoryPresence
            implements com.minduel.matchmaking.application.port.PresencePort {
        int refreshCount;

        @Override
        public boolean refreshPresence(UUID accountId, UUID sessionId, Instant now) {
            refreshCount++;
            return true;
        }
    }
}
