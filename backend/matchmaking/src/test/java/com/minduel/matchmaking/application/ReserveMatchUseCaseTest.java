package com.minduel.matchmaking.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.common.redis.RedisKeys;
import com.minduel.matchmaking.application.ReserveMatchUseCase.ReserveMatchCommand;
import com.minduel.matchmaking.application.ReserveMatchUseCase.ReserveMatchResult;
import com.minduel.matchmaking.application.port.AtomicMatchReservationPort;
import com.minduel.matchmaking.application.port.MatchEventPublisher;
import com.minduel.matchmaking.domain.QueuePartition;
import com.minduel.matchmaking.infrastructure.redis.AtomicReservationCommand;
import com.minduel.matchmaking.infrastructure.redis.AtomicReservationResult;
import com.minduel.matchmaking.infrastructure.redis.AtomicReservationResultCode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

final class ReserveMatchUseCaseTest {
    private static final Instant NOW = Instant.parse("2026-07-19T21:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private FakeAtomic atomic;
    private InMemoryMatchReservationStore store;
    private RecordingEvents events;
    private ReserveMatchUseCase useCase;
    private UUID accountLow;
    private UUID accountHigh;
    private QueuePartition partition;

    @BeforeEach
    void setUp() {
        atomic = new FakeAtomic();
        store = new InMemoryMatchReservationStore();
        events = new RecordingEvents();
        useCase = new ReserveMatchUseCase(atomic, store, events, CLOCK);
        // Lexicographic order for canonical pairing
        accountLow = UUID.fromString("11111111-1111-1111-1111-111111111111");
        accountHigh = UUID.fromString("22222222-2222-2222-2222-222222222222");
        partition = QueuePartition.random("en", "v1", "global");
        atomic.result = AtomicReservationResult.success(UUID.randomUUID(), "0");
    }

    @Test
    void reservesAtomicallyPersistsDurableRecordAndPublishesMatchFound() {
        atomic.result = null; // filled in reserve with command match id
        AtomicReference<UUID> matchFromScript = new AtomicReference<>();
        atomic.handler = cmd -> {
            matchFromScript.set(cmd.matchId());
            return AtomicReservationResult.success(cmd.matchId(), "0");
        };

        ReserveMatchResult result = useCase.reserve(command(accountHigh, accountLow));

        assertEquals(matchFromScript.get(), result.matchId());
        assertEquals(0L, result.leaseVersion());
        assertEquals(NOW, result.reservedAt().toInstant());
        assertEquals(NOW.plusSeconds(20), result.leaseExpiresAt().toInstant());
        assertEquals(partition.key(), result.partitionKey());

        var durable = store.findById(result.matchId()).orElseThrow();
        assertEquals("RESERVED", durable.state());
        assertEquals(accountLow, durable.accountAId());
        assertEquals(accountHigh, durable.accountBId());
        assertEquals(1, events.found.size());
        assertEquals(result.matchId(), events.found.get(0).matchId());
        assertEquals(Duration.ofSeconds(20), ReserveMatchUseCase.ACCEPTANCE_LEASE);
        assertEquals(RedisKeys.RESERVATION_TTL, ReserveMatchUseCase.REDIS_RESERVATION_TTL);
    }

    @Test
    void atomicFailureDoesNotPersistOrPublish() {
        atomic.handler = cmd -> AtomicReservationResult.failure(AtomicReservationResultCode.NOT_IN_QUEUE);
        assertThrows(StateConflictException.class, () -> useCase.reserve(command(accountLow, accountHigh)));
        assertTrue(store.findDueForExpiry(NOW.plusSeconds(100)).isEmpty());
        assertTrue(events.found.isEmpty());
    }

    @Test
    void ordersAccountsCanonicallyInRedisCommand() {
        atomic.handler = cmd -> {
            assertTrue(cmd.accountA().toString().compareTo(cmd.accountB().toString()) < 0);
            assertEquals(RedisKeys.reservation(cmd.matchId()), cmd.reservationKey());
            assertEquals(
                    20L,
                    Duration.between(NOW, Instant.ofEpochMilli(cmd.expiryEpochMillis()))
                            .toSeconds());
            return AtomicReservationResult.success(cmd.matchId(), "0");
        };
        useCase.reserve(command(accountHigh, accountLow));
    }

    private ReserveMatchCommand command(UUID a, UUID b) {
        return new ReserveMatchCommand(
                a,
                b,
                partition,
                "matching-v1",
                Map.of("pairScore", "0.70"),
                RedisKeys.liveContextValue(RedisKeys.LIVE_CONTEXT_KIND_QUEUE, UUID.randomUUID()),
                RedisKeys.liveContextValue(RedisKeys.LIVE_CONTEXT_KIND_QUEUE, UUID.randomUUID()),
                "eligible",
                UUID.randomUUID(),
                UUID.randomUUID());
    }

    private static final class FakeAtomic implements AtomicMatchReservationPort {
        AtomicReservationResult result;
        java.util.function.Function<AtomicReservationCommand, AtomicReservationResult> handler;

        @Override
        public AtomicReservationResult reserve(AtomicReservationCommand command) {
            if (handler != null) {
                return handler.apply(command);
            }
            return result != null ? result : AtomicReservationResult.success(command.matchId(), "0");
        }
    }

    private static final class RecordingEvents implements MatchEventPublisher {
        final List<Found> found = new ArrayList<>();
        final List<Released> released = new ArrayList<>();

        record Found(UUID matchId, UUID a, UUID b, Instant expires, long lease) {}

        record Released(UUID matchId, UUID a, UUID b, String reason) {}

        @Override
        public void publishMatchFound(
                UUID matchId, UUID accountAId, UUID accountBId, Instant leaseExpiresAt, long leaseVersion) {
            found.add(new Found(matchId, accountAId, accountBId, leaseExpiresAt, leaseVersion));
        }

        @Override
        public void publishMatchReleased(UUID matchId, UUID accountAId, UUID accountBId, String reasonCode) {
            released.add(new Released(matchId, accountAId, accountBId, reasonCode));
        }
    }
}
