package com.minduel.matchmaking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.matchmaking.application.AcceptMatchCommand;
import com.minduel.matchmaking.application.ActorContext;
import com.minduel.matchmaking.application.InMemoryMatchReservationStore;
import com.minduel.matchmaking.application.InMemoryQueuePorts.LiveContexts;
import com.minduel.matchmaking.application.MatchLeaseExpiryJob;
import com.minduel.matchmaking.application.ObjectForbiddenException;
import com.minduel.matchmaking.application.RespondToMatchResult;
import com.minduel.matchmaking.application.RespondToMatchUseCase;
import com.minduel.matchmaking.application.StateConflictException;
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
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Match acceptance lease integration (KB §11.6): both accept, decline, timeout, stale lease version,
 * and duplicate responses.
 */
final class MatchAcceptanceIntegrationTest {
    private static final Instant T0 = Instant.parse("2026-07-19T23:00:00Z");

    private AtomicReference<Instant> now;
    private Clock clock;
    private InMemoryMatchReservationStore store;
    private LiveContexts live;
    private RecordingEvents events;
    private RecordingRestore restore;
    private FakeBattles battles;
    private RespondToMatchUseCase respond;
    private MatchLeaseExpiryJob expiryJob;
    private UUID accountA;
    private UUID accountB;
    private UUID matchId;

    @BeforeEach
    void setUp() {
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
        store = new InMemoryMatchReservationStore();
        live = new LiveContexts();
        events = new RecordingEvents();
        restore = new RecordingRestore();
        battles = new FakeBattles();
        respond = new RespondToMatchUseCase(store, battles, live, restore, events, clock);
        expiryJob = new MatchLeaseExpiryJob(store, live, restore, events, clock);
        accountA = UUID.fromString("11111111-1111-1111-1111-111111111111");
        accountB = UUID.fromString("22222222-2222-2222-2222-222222222222");
        matchId = UUID.randomUUID();
        seedReserved(matchId, T0.plusSeconds(20));
    }

    @Test
    void bothAcceptCreatesBattle() {
        RespondToMatchResult first = respond.respond(accept(matchId, 0, "k-accept-a-0000001"), actor(accountA));
        assertEquals(RespondToMatchResult.State.PENDING, first.state());
        assertNull(first.battleId());

        RespondToMatchResult second =
                respond.respond(accept(matchId, 0, "k-accept-b-0000001"), actor(accountB));
        assertEquals(RespondToMatchResult.State.ACCEPTED, second.state());
        assertNotNull(second.battleId());
        assertEquals(1, battles.created.get());
        assertEquals("ACCEPTED", store.findById(matchId).orElseThrow().state());
        assertTrue(live.find(accountA).isEmpty());
        assertTrue(live.find(accountB).isEmpty());
    }

    @Test
    void declineReleasesAndRestoresBoth() {
        RespondToMatchResult declined = respond.respond(
                new AcceptMatchCommand(
                        matchId, AcceptMatchCommand.Decision.DECLINE, 0, "k-decline-a-0000001"),
                actor(accountA));
        assertEquals(RespondToMatchResult.State.DECLINED, declined.state());
        assertEquals("RELEASED", store.findById(matchId).orElseThrow().state());
        assertEquals(1, events.released.size());
        assertEquals("DECLINED", events.released.get(0).reason());
        assertEquals(2, restore.restored.size());
    }

    @Test
    void timeoutExpiryViaJobPublishesMatchReleased() {
        now.set(T0.plusSeconds(25));
        MatchLeaseExpiryJob.ExpiryReport report = expiryJob.run();
        assertEquals(1, report.expiredCount());
        assertEquals("EXPIRED", store.findById(matchId).orElseThrow().state());
        assertEquals(MatchLeaseExpiryJob.REASON_LEASE_EXPIRED, events.released.get(0).reason());
        assertTrue(live.find(accountA).isEmpty());
        assertEquals(2, restore.restored.size());
    }

    @Test
    void respondOnTimeoutMarksExpiredWithoutBattle() {
        now.set(T0.plusSeconds(25));
        RespondToMatchResult result =
                respond.respond(accept(matchId, 0, "k-accept-late-00001"), actor(accountA));
        assertEquals(RespondToMatchResult.State.EXPIRED, result.state());
        assertNull(result.battleId());
        assertEquals(0, battles.created.get());
        assertEquals("EXPIRED", store.findById(matchId).orElseThrow().state());
    }

    @Test
    void staleLeaseVersionIsRejected() {
        assertThrows(
                StateConflictException.class,
                () -> respond.respond(accept(matchId, 99, "k-stale-lease-000001"), actor(accountA)));
        assertEquals("RESERVED", store.findById(matchId).orElseThrow().state());
        assertNull(store.findById(matchId).orElseThrow().accountADecision());
    }

    @Test
    void duplicateAcceptIsIdempotentWithoutSecondBattle() {
        respond.respond(accept(matchId, 0, "k-accept-a-0000001"), actor(accountA));
        RespondToMatchResult dup =
                respond.respond(accept(matchId, 0, "k-accept-a-0000001"), actor(accountA));
        assertEquals(RespondToMatchResult.State.PENDING, dup.state());
        assertEquals(0, battles.created.get());
        // Decision remains single ACCEPT on A.
        assertEquals("ACCEPT", store.findById(matchId).orElseThrow().accountADecision());
    }

    @Test
    void nonParticipantCannotRespond() {
        assertThrows(
                ObjectForbiddenException.class,
                () -> respond.respond(
                        accept(matchId, 0, "k-accept-x-0000001"), actor(UUID.randomUUID())));
    }

    private void seedReserved(UUID id, Instant expiresAt) {
        store.save(new MatchReservation(
                id,
                accountA,
                accountB,
                "RANDOM",
                "en",
                null,
                "matching-v1",
                Map.of("pairScore", "0.70"),
                0L,
                expiresAt.minusSeconds(20),
                expiresAt,
                "RESERVED",
                null,
                null));
        live.put(accountA, new LiveContextPort.LiveContext(LiveContextPort.Kind.RESERVATION, id));
        live.put(accountB, new LiveContextPort.LiveContext(LiveContextPort.Kind.RESERVATION, id));
    }

    private static AcceptMatchCommand accept(UUID matchId, long leaseVersion, String key) {
        return new AcceptMatchCommand(
                matchId, AcceptMatchCommand.Decision.ACCEPT, leaseVersion, key);
    }

    private static ActorContext actor(UUID accountId) {
        return new ActorContext(UUID.randomUUID(), Optional.of(accountId), "127.0.0.1");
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

        record Released(UUID matchId, String reason) {}

        @Override
        public void publishMatchFound(
                UUID matchId, UUID accountAId, UUID accountBId, Instant leaseExpiresAt, long leaseVersion) {}

        @Override
        public void publishMatchReleased(
                UUID matchId, UUID accountAId, UUID accountBId, String reasonCode) {
            released.add(new Released(matchId, reasonCode));
        }
    }
}
