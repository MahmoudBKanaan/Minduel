package com.minduel.matchmaking.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.matchmaking.application.InMemoryQueuePorts.LiveContexts;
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
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

final class MatchLeaseExpiryJobTest {
    private static final Instant NOW = Instant.parse("2026-07-19T21:00:20Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private InMemoryMatchReservationStore store;
    private LiveContexts live;
    private RecordingEvents events;
    private RecordingRestore restore;
    private MatchLeaseExpiryJob job;
    private UUID accountA;
    private UUID accountB;

    @BeforeEach
    void setUp() {
        store = new InMemoryMatchReservationStore();
        live = new LiveContexts();
        events = new RecordingEvents();
        restore = new RecordingRestore();
        job = new MatchLeaseExpiryJob(store, live, restore, events, CLOCK);
        accountA = UUID.fromString("11111111-1111-1111-1111-111111111111");
        accountB = UUID.fromString("22222222-2222-2222-2222-222222222222");
    }

    @Test
    void expiresStaleReservationsClearsLiveContextsRestoresAndPublishesReleased() {
        UUID matchId = UUID.randomUUID();
        Instant reservedAt = NOW.minusSeconds(25);
        Instant expiresAt = NOW.minusSeconds(5);
        store.save(new MatchReservation(
                matchId,
                accountA,
                accountB,
                "RANDOM",
                "en",
                null,
                "matching-v1",
                Map.of(),
                0L,
                reservedAt,
                expiresAt,
                "RESERVED",
                "ACCEPT",
                null));
        live.put(accountA, new LiveContextPort.LiveContext(LiveContextPort.Kind.RESERVATION, matchId));
        live.put(accountB, new LiveContextPort.LiveContext(LiveContextPort.Kind.RESERVATION, matchId));

        MatchLeaseExpiryJob.ExpiryReport report = job.run();

        assertEquals(1, report.expiredCount());
        assertEquals(List.of(matchId), report.matchIds());
        assertEquals("EXPIRED", store.findById(matchId).orElseThrow().state());
        assertTrue(live.find(accountA).isEmpty());
        assertTrue(live.find(accountB).isEmpty());
        assertEquals(2, restore.restored.size());
        assertEquals(1, events.released.size());
        assertEquals(
                MatchLeaseExpiryJob.REASON_LEASE_EXPIRED, events.released.get(0).reason());
        assertEquals(matchId, events.released.get(0).matchId());
    }

    @Test
    void ignoresActiveLeasesStillWithinWindow() {
        UUID matchId = UUID.randomUUID();
        store.save(new MatchReservation(
                matchId,
                accountA,
                accountB,
                "RANDOM",
                "en",
                null,
                "matching-v1",
                Map.of(),
                0L,
                NOW.minusSeconds(5),
                NOW.plusSeconds(15),
                "RESERVED",
                null,
                null));

        MatchLeaseExpiryJob.ExpiryReport report = job.run();
        assertEquals(0, report.expiredCount());
        assertEquals("RESERVED", store.findById(matchId).orElseThrow().state());
        assertTrue(events.released.isEmpty());
    }

    @Test
    void doesNotTouchAlreadyReleasedOrAccepted() {
        UUID released = UUID.randomUUID();
        UUID accepted = UUID.randomUUID();
        store.save(new MatchReservation(
                released,
                accountA,
                accountB,
                "RANDOM",
                "en",
                null,
                "matching-v1",
                Map.of(),
                0L,
                NOW.minusSeconds(40),
                NOW.minusSeconds(20),
                "RELEASED",
                "DECLINE",
                null));
        UUID accountC = UUID.fromString("33333333-3333-3333-3333-333333333333");
        store.save(new MatchReservation(
                accepted,
                accountA,
                accountC,
                "RANDOM",
                "en",
                null,
                "matching-v1",
                Map.of(),
                0L,
                NOW.minusSeconds(40),
                NOW.minusSeconds(20),
                "ACCEPTED",
                "ACCEPT",
                "ACCEPT"));

        assertEquals(0, job.run().expiredCount());
        assertTrue(events.released.isEmpty());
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
        public void publishMatchReleased(UUID matchId, UUID accountAId, UUID accountBId, String reasonCode) {
            released.add(new Released(matchId, accountAId, accountBId, reasonCode));
        }
    }
}
