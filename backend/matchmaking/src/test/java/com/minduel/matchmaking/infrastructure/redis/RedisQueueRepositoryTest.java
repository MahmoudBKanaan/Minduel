package com.minduel.matchmaking.infrastructure.redis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.common.redis.RedisKeys;
import com.minduel.matchmaking.application.QueueMembership;
import com.minduel.matchmaking.application.port.QueueCleanupPort.OrphanQueueLiveContext;
import com.minduel.matchmaking.application.port.QueueCleanupPort.StaleMembership;
import com.minduel.matchmaking.domain.QueuePartition;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

final class RedisQueueRepositoryTest {
    private InMemoryRedisQueueCommands redis;
    private RedisQueueRepository repository;
    private UUID accountId;
    private UUID membershipId;
    private QueuePartition partition;
    private Instant joinedAt;

    @BeforeEach
    void setUp() {
        redis = new InMemoryRedisQueueCommands();
        repository = new RedisQueueRepository(redis, Duration.ofSeconds(45), Duration.ofHours(24));
        accountId = UUID.randomUUID();
        membershipId = UUID.randomUUID();
        partition = QueuePartition.random("en", "v1", "global");
        joinedAt = Instant.parse("2026-07-19T12:00:00Z");
    }

    @Test
    void enqueueUsesSortedSetForJoinTimeAndHashForMembership() {
        QueueMembership membership = repository.enqueue(
                membershipId, accountId, partition, joinedAt, "join-idempotency-01", null);

        assertEquals(membershipId, membership.membershipId());
        assertEquals(1L, redis.zCard(partition.key()));
        assertEquals(
                (double) joinedAt.toEpochMilli(),
                redis.zScore(partition.key(), accountId.toString()).orElseThrow());
        assertFalse(redis.hGetAll(RedisKeys.queueMember(accountId)).isEmpty());
        assertEquals(1L, repository.globalQueueDepth());
        assertEquals(1L, repository.partitionDepth(partition.key()));
    }

    @Test
    void findByAccountAndIdempotencyRoundTrip() {
        repository.enqueue(membershipId, accountId, partition, joinedAt, "join-idempotency-01", null);

        Optional<QueueMembership> byAccount = repository.findByAccount(accountId);
        assertTrue(byAccount.isPresent());
        assertEquals(membershipId, byAccount.get().membershipId());

        Optional<QueueMembership> byKey =
                repository.findByIdempotency(accountId, "join-idempotency-01");
        assertTrue(byKey.isPresent());
        assertEquals(membershipId, byKey.get().membershipId());
    }

    @Test
    void removeByAccountClearsZsetHashAndIndex() {
        repository.enqueue(membershipId, accountId, partition, joinedAt, "join-idempotency-01", null);
        Optional<QueueMembership> removed = repository.removeByAccount(accountId);
        assertTrue(removed.isPresent());
        assertTrue(repository.findByAccount(accountId).isEmpty());
        assertEquals(0L, redis.zCard(partition.key()));
        assertEquals(0L, repository.globalQueueDepth());
    }

    @Test
    void refreshTtlOnlyForExpectedMembership() {
        repository.enqueue(membershipId, accountId, partition, joinedAt, "join-idempotency-01", null);
        Instant heartbeat = joinedAt.plusSeconds(10);
        assertTrue(repository.refreshTtl(accountId, membershipId, heartbeat));
        assertEquals(heartbeat, repository.findByAccount(accountId).orElseThrow().heartbeatAt());
        // Score remains join time (waiting fairness).
        assertEquals(
                (double) joinedAt.toEpochMilli(),
                redis.zScore(partition.key(), accountId.toString()).orElseThrow());
        assertFalse(repository.refreshTtl(accountId, UUID.randomUUID(), heartbeat.plusSeconds(1)));
    }

    @Test
    void listAndRemoveStaleMemberships() {
        repository.enqueue(membershipId, accountId, partition, joinedAt, "join-idempotency-01", null);
        Instant before = joinedAt.plusSeconds(1);
        List<StaleMembership> stale = repository.listStaleMemberships(before, 10);
        assertEquals(1, stale.size());
        assertTrue(repository.removeStaleMembership(accountId, membershipId));
        assertTrue(repository.findByAccount(accountId).isEmpty());
        assertEquals(0L, redis.zCard(partition.key()));
    }

    @Test
    void clearsOrphanQueueLiveContextOnlyWhenMembershipGone() {
        repository.enqueue(membershipId, accountId, partition, joinedAt, "join-idempotency-01", null);
        String liveKey = RedisKeys.accountLiveContext(accountId);
        redis.set(
                liveKey,
                RedisKeys.liveContextValue(RedisKeys.LIVE_CONTEXT_KIND_QUEUE, membershipId),
                Duration.ofMinutes(5));

        // Membership still present — refuse clear.
        assertFalse(repository.clearOrphanQueueLiveContext(accountId, membershipId));
        assertTrue(redis.get(liveKey).isPresent());

        repository.removeStaleMembership(accountId, membershipId);
        assertTrue(repository.clearOrphanQueueLiveContext(accountId, membershipId));
        assertTrue(redis.get(liveKey).isEmpty());
    }

    @Test
    void neverClearsBattleLiveContext() {
        UUID battleId = UUID.randomUUID();
        String liveKey = RedisKeys.accountLiveContext(accountId);
        redis.set(
                liveKey,
                RedisKeys.liveContextValue(RedisKeys.LIVE_CONTEXT_KIND_BATTLE, battleId),
                Duration.ofMinutes(5));
        assertFalse(repository.clearOrphanQueueLiveContext(accountId, membershipId));
        assertTrue(redis.get(liveKey).isPresent());
    }

    @Test
    void listOrphanQueueLiveContextsWhenHashMissing() {
        // Index still has account but membership hash gone and QUEUE live context remains.
        redis.sAdd(RedisQueueRepository.QUEUE_ACCOUNTS_INDEX, accountId.toString());
        redis.set(
                RedisKeys.accountLiveContext(accountId),
                RedisKeys.liveContextValue(RedisKeys.LIVE_CONTEXT_KIND_QUEUE, membershipId),
                Duration.ofMinutes(5));
        List<OrphanQueueLiveContext> orphans = repository.listOrphanQueueLiveContexts(10);
        assertEquals(1, orphans.size());
        assertEquals(accountId, orphans.get(0).accountId());
        assertEquals(membershipId, orphans.get(0).membershipId());
    }

    @Test
    void repositoryIsServerSideOnlyContract() {
        // Guardrail: no client polling API surface — only membership port methods for server use cases.
        assertTrue(RedisQueueRepository.class.getMethods().length > 0);
        assertFalse(
                java.util.Arrays.stream(RedisQueueRepository.class.getMethods())
                        .anyMatch(m -> m.getName().toLowerCase().contains("poll")));
    }
}
