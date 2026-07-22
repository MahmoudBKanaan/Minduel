package com.minduel.matchmaking.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.matchmaking.application.InMemoryQueuePorts.CancelIdempotency;
import com.minduel.matchmaking.application.InMemoryQueuePorts.Churn;
import com.minduel.matchmaking.application.InMemoryQueuePorts.LiveContexts;
import com.minduel.matchmaking.application.InMemoryQueuePorts.Memberships;
import com.minduel.matchmaking.application.port.LiveContextPort;
import com.minduel.matchmaking.domain.QueuePartition;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

final class CancelQueueUseCaseTest {
    private static final Instant NOW = Instant.parse("2026-07-19T12:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private Memberships memberships;
    private LiveContexts live;
    private Churn churn;
    private CancelIdempotency idempotency;
    private CancelQueueUseCase useCase;
    private UUID accountId;

    @BeforeEach
    void setUp() {
        memberships = new Memberships();
        live = new LiveContexts();
        churn = new Churn();
        idempotency = new CancelIdempotency();
        useCase = new CancelQueueUseCase(memberships, live, churn, idempotency, CLOCK);
        accountId = UUID.randomUUID();
    }

    @Test
    void requiresOwner() {
        assertThrows(
                AuthenticationFailureException.class,
                () -> useCase.cancel(
                        new CancelQueueCommand("cancel-current-queue-01"),
                        new ActorContext(UUID.randomUUID(), Optional.empty(), "x")));
    }

    @Test
    void removesMembershipClearsLiveContextAndAppliesCooldown() {
        UUID membershipId = UUID.randomUUID();
        QueuePartition partition = QueuePartition.random("en", "v1", "global");
        memberships.enqueue(
                membershipId, accountId, partition, NOW, "join-key-abcdefgh", null);
        live.tryClaimQueue(accountId, membershipId);

        CancelQueueResult result = useCase.cancel(
                new CancelQueueCommand("cancel-current-queue-01"), actor(accountId));

        assertTrue(result.cancelled());
        assertNotNull(result.cooldownUntil());
        assertEquals(NOW.plusSeconds(30), result.cooldownUntil().toInstant());
        assertTrue(memberships.findByAccount(accountId).isEmpty());
        assertTrue(live.find(accountId).isEmpty());
        assertTrue(churn.cooldownUntil(accountId).isPresent());
    }

    @Test
    void permitsAlreadyCancelledReplayIdempotently() {
        CancelQueueResult first = useCase.cancel(
                new CancelQueueCommand("cancel-current-queue-01"), actor(accountId));
        assertFalse(first.cancelled());
        assertNotNull(first.cooldownUntil());

        CancelQueueResult second = useCase.cancel(
                new CancelQueueCommand("cancel-current-queue-01"), actor(accountId));
        assertFalse(second.cancelled());
        assertEquals(first.cooldownUntil(), second.cooldownUntil());
    }

    @Test
    void clearsQueueLiveContextEvenIfMembershipAlreadyGone() {
        live.put(accountId, new LiveContextPort.LiveContext(LiveContextPort.Kind.QUEUE, UUID.randomUUID()));
        CancelQueueResult result = useCase.cancel(
                new CancelQueueCommand("cancel-current-queue-02"), actor(accountId));
        assertFalse(result.cancelled());
        assertTrue(live.find(accountId).isEmpty());
    }

    private static ActorContext actor(UUID accountId) {
        return new ActorContext(UUID.randomUUID(), Optional.of(accountId), "x");
    }
}
