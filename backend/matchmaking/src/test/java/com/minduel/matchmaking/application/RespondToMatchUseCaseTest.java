package com.minduel.matchmaking.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.matchmaking.application.InMemoryQueuePorts.LiveContexts;
import com.minduel.matchmaking.application.port.BattleCreationPort;
import com.minduel.matchmaking.application.port.LiveContextPort;
import com.minduel.matchmaking.application.port.MatchEventPublisher;
import com.minduel.matchmaking.application.port.QueueRestorePort;
import com.minduel.matchmaking.domain.MatchReservation;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

final class RespondToMatchUseCaseTest {
    private static final Instant NOW = Instant.parse("2026-07-19T21:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private InMemoryMatchReservationStore store;
    private LiveContexts live;
    private RecordingEvents events;
    private RecordingRestore restore;
    private FakeBattles battles;
    private RespondToMatchUseCase useCase;
    private UUID accountA;
    private UUID accountB;
    private UUID matchId;

    @BeforeEach
    void setUp() {
        store = new InMemoryMatchReservationStore();
        live = new LiveContexts();
        events = new RecordingEvents();
        restore = new RecordingRestore();
        battles = new FakeBattles();
        useCase = new RespondToMatchUseCase(store, battles, live, restore, events, CLOCK);
        accountA = UUID.fromString("11111111-1111-1111-1111-111111111111");
        accountB = UUID.fromString("22222222-2222-2222-2222-222222222222");
        matchId = UUID.randomUUID();
        store.save(reserved(matchId, accountA, accountB, NOW.plusSeconds(20)));
        live.put(accountA, new LiveContextPort.LiveContext(LiveContextPort.Kind.RESERVATION, matchId));
        live.put(accountB, new LiveContextPort.LiveContext(LiveContextPort.Kind.RESERVATION, matchId));
    }

    @Test
    void requiresAuthenticatedActor() {
        assertThrows(
                AuthenticationFailureException.class,
                () -> useCase.respond(
                        accept(matchId),
                        new ActorContext(UUID.randomUUID(), Optional.empty(), "test")));
    }

    @Test
    void commandRejectsNegativeLeaseVersion() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new AcceptMatchCommand(
                        matchId, AcceptMatchCommand.Decision.ACCEPT, -1, "accept-match-key-01"));
    }

    @Test
    void singleAcceptLeavesPendingWithoutBattle() {
        RespondToMatchResult result = useCase.respond(accept(matchId), actor(accountA));
        assertEquals(RespondToMatchResult.State.PENDING, result.state());
        assertNull(result.battleId());
        assertEquals(0, battles.created.get());
        assertEquals("ACCEPT", store.findById(matchId).orElseThrow().accountADecision());
    }

    @Test
    void bothAcceptCreatesBattle() {
        useCase.respond(accept(matchId), actor(accountA));
        RespondToMatchResult result = useCase.respond(
                new AcceptMatchCommand(
                        matchId, AcceptMatchCommand.Decision.ACCEPT, 0, "accept-match-key-02"),
                actor(accountB));
        assertEquals(RespondToMatchResult.State.ACCEPTED, result.state());
        assertNotNull(result.battleId());
        assertEquals("ACCEPTED", store.findById(matchId).orElseThrow().state());
        assertEquals(1, battles.created.get());
        assertTrue(live.find(accountA).isEmpty());
        assertTrue(live.find(accountB).isEmpty());
    }

    @Test
    void declineReleasesLeaseAndPublishesMatchReleased() {
        RespondToMatchResult result = useCase.respond(
                new AcceptMatchCommand(
                        matchId, AcceptMatchCommand.Decision.DECLINE, 0, "decline-match-key-01"),
                actor(accountA));
        assertEquals(RespondToMatchResult.State.DECLINED, result.state());
        assertNull(result.battleId());
        assertEquals("RELEASED", store.findById(matchId).orElseThrow().state());
        assertEquals(1, events.released.size());
        assertEquals("DECLINED", events.released.get(0).reason());
        assertEquals(2, restore.restored.size());
        assertTrue(live.find(accountA).isEmpty());
        assertTrue(live.find(accountB).isEmpty());
    }

    @Test
    void decisionIsRecordedOnce() {
        useCase.respond(accept(matchId), actor(accountA));
        RespondToMatchResult replay = useCase.respond(accept(matchId), actor(accountA));
        assertEquals(RespondToMatchResult.State.PENDING, replay.state());
        // Still only one ACCEPT on A — second call did not create battle alone.
        assertEquals(0, battles.created.get());
    }

    @Test
    void rejectsNonParticipant() {
        assertThrows(
                ObjectForbiddenException.class,
                () -> useCase.respond(accept(matchId), actor(UUID.randomUUID())));
    }

    @Test
    void expiredLeaseExpiresWithoutBattle() {
        UUID expiredMatch = UUID.randomUUID();
        store.save(reserved(expiredMatch, accountA, accountB, NOW.minusSeconds(1)));
        live.put(accountA, new LiveContextPort.LiveContext(LiveContextPort.Kind.RESERVATION, expiredMatch));
        live.put(accountB, new LiveContextPort.LiveContext(LiveContextPort.Kind.RESERVATION, expiredMatch));

        RespondToMatchResult result = useCase.respond(
                new AcceptMatchCommand(
                        expiredMatch, AcceptMatchCommand.Decision.ACCEPT, 0, "accept-match-key-03"),
                actor(accountA));
        assertEquals(RespondToMatchResult.State.EXPIRED, result.state());
        assertNull(result.battleId());
        assertEquals("EXPIRED", store.findById(expiredMatch).orElseThrow().state());
        assertEquals(1, events.released.size());
        assertEquals("LEASE_EXPIRED", events.released.get(0).reason());
    }

    private static AcceptMatchCommand accept(UUID matchId) {
        return new AcceptMatchCommand(
                matchId, AcceptMatchCommand.Decision.ACCEPT, 0, "accept-match-key-01");
    }

    private static ActorContext actor(UUID accountId) {
        return new ActorContext(UUID.randomUUID(), Optional.of(accountId), "test");
    }

    private static MatchReservation reserved(UUID id, UUID a, UUID b, Instant expiresAt) {
        Instant reservedAt = expiresAt.minusSeconds(20);
        return new MatchReservation(
                id,
                a,
                b,
                "RANDOM",
                "en",
                null,
                "matching-v1",
                Map.of("pairScore", "0.7"),
                0L,
                reservedAt,
                expiresAt,
                "RESERVED",
                null,
                null);
    }

    private static final class FakeBattles implements BattleCreationPort {
        final AtomicInteger created = new AtomicInteger();

        @Override
        public UUID createBattleFromAcceptedMatch(MatchReservation reservation) {
            created.incrementAndGet();
            return UUID.randomUUID();
        }
    }

    private static final class RecordingRestore implements QueueRestorePort {
        final List<UUID> restored = new ArrayList<>();

        @Override
        public boolean restoreEligibleAfterRelease(UUID accountId, String reasonCode) {
            restored.add(accountId);
            return true;
        }
    }

    private static final class RecordingEvents implements MatchEventPublisher {
        final List<Released> released = new ArrayList<>();

        record Released(UUID matchId, UUID a, UUID b, String reason) {}

        @Override
        public void publishMatchFound(
                UUID matchId, UUID accountAId, UUID accountBId, Instant leaseExpiresAt, long leaseVersion) {}

        @Override
        public void publishMatchReleased(
                UUID matchId, UUID accountAId, UUID accountBId, String reasonCode) {
            released.add(new Released(matchId, accountAId, accountBId, reasonCode));
        }
    }
}
