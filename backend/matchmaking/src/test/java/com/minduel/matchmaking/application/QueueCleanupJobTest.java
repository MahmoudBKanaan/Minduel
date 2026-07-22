package com.minduel.matchmaking.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.common.redis.RedisKeys;
import com.minduel.matchmaking.domain.QueuePartition;
import com.minduel.matchmaking.infrastructure.redis.InMemoryRedisQueueCommands;
import com.minduel.matchmaking.infrastructure.redis.RedisQueueRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

final class QueueCleanupJobTest {
    private static final Instant NOW = Instant.parse("2026-07-19T12:00:45Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private InMemoryRedisQueueCommands redis;
    private RedisQueueRepository repository;
    private QueueCleanupJob job;

    @BeforeEach
    void setUp() {
        redis = new InMemoryRedisQueueCommands();
        repository = new RedisQueueRepository(redis, Duration.ofSeconds(45), Duration.ofHours(1));
        job = new QueueCleanupJob(repository, CLOCK, Duration.ofSeconds(45), 500);
    }

    @Test
    void removesExpiredMembershipsAndClearsOrphanQueueLiveContext() {
        UUID accountId = UUID.randomUUID();
        UUID membershipId = UUID.randomUUID();
        QueuePartition partition = QueuePartition.random("en", "v1", "global");
        Instant joinedAt = NOW.minusSeconds(60);
        repository.enqueue(membershipId, accountId, partition, joinedAt, "join-cleanup-key-01", null);
        redis.set(
                RedisKeys.accountLiveContext(accountId),
                RedisKeys.liveContextValue(RedisKeys.LIVE_CONTEXT_KIND_QUEUE, membershipId),
                Duration.ofMinutes(5));

        // Stale: heartbeat (joinedAt) is older than NOW - 45s.
        QueueCleanupJob.CleanupReport report = job.run();

        assertEquals(1, report.staleMembershipsRemoved());
        assertTrue(repository.findByAccount(accountId).isEmpty());
        assertTrue(redis.get(RedisKeys.accountLiveContext(accountId)).isEmpty());
        assertEquals(0L, redis.zCard(partition.key()));
    }

    @Test
    void doesNotRemoveFreshMemberships() {
        UUID accountId = UUID.randomUUID();
        UUID membershipId = UUID.randomUUID();
        QueuePartition partition = QueuePartition.random("ar", "v1", "global");
        repository.enqueue(
                membershipId, accountId, partition, NOW.minusSeconds(5), "join-cleanup-key-02", null);

        QueueCleanupJob.CleanupReport report = job.run();

        assertEquals(0, report.staleMembershipsRemoved());
        assertTrue(repository.findByAccount(accountId).isPresent());
    }

    @Test
    void neverClearsBattleLiveContextDuringCleanup() {
        UUID accountId = UUID.randomUUID();
        UUID battleId = UUID.randomUUID();
        redis.sAdd(RedisQueueRepository.QUEUE_ACCOUNTS_INDEX, accountId.toString());
        redis.set(
                RedisKeys.accountLiveContext(accountId),
                RedisKeys.liveContextValue(RedisKeys.LIVE_CONTEXT_KIND_BATTLE, battleId),
                Duration.ofMinutes(5));

        job.run();

        assertTrue(redis.get(RedisKeys.accountLiveContext(accountId)).isPresent());
    }

    @Test
    void clearsResidualOrphanQueueLiveContext() {
        UUID accountId = UUID.randomUUID();
        UUID membershipId = UUID.randomUUID();
        redis.sAdd(RedisQueueRepository.QUEUE_ACCOUNTS_INDEX, accountId.toString());
        redis.set(
                RedisKeys.accountLiveContext(accountId),
                RedisKeys.liveContextValue(RedisKeys.LIVE_CONTEXT_KIND_QUEUE, membershipId),
                Duration.ofMinutes(5));

        QueueCleanupJob.CleanupReport report = job.run();
        assertTrue(report.orphanLiveContextsCleared() >= 1
                || repository.listOrphanQueueLiveContexts(10).isEmpty());
        assertTrue(redis.get(RedisKeys.accountLiveContext(accountId)).isEmpty());
    }
}
