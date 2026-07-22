package com.minduel.battle.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.application.BattleRecoveryUseCase.RecoveryCommand;
import com.minduel.battle.application.BattleRecoveryUseCase.RecoveryResult;
import com.minduel.battle.application.port.BattleAggregatePort;
import com.minduel.battle.domain.BattleAggregate;
import com.minduel.battle.domain.BattleState;
import com.minduel.battle.domain.BattleStateEvent;
import com.minduel.battle.domain.BattleStateEventRepository;
import com.minduel.battle.domain.ParticipantSeat;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

final class BattleRecoveryUseCaseTest {
    private static final Instant NOW = Instant.parse("2026-07-21T19:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private InMemoryAggregates aggregates;
    private InMemoryEvents events;
    private BattleRecoveryUseCase useCase;
    private UUID battleId;
    private UUID accountA;
    private UUID accountB;

    @BeforeEach
    void setUp() {
        aggregates = new InMemoryAggregates();
        events = new InMemoryEvents();
        useCase = new BattleRecoveryUseCase(aggregates, events, CLOCK);
        battleId = UUID.randomUUID();
        accountA = UUID.fromString("11111111-1111-1111-1111-111111111111");
        accountB = UUID.fromString("22222222-2222-2222-2222-222222222222");
        aggregates.put(createBattle());
        events.append(event(1, "BATTLE_CREATED"));
        events.append(event(2, "CONTROL_CONNECTED"));
        events.append(event(3, "MEDIA_CONNECTED"));
    }

    @Test
    void returnsParticipantSpecificSnapshotAndReplayAfterAck() {
        RecoveryResult result = useCase.recover(
                new RecoveryCommand(battleId, 1L, false), actor(accountA));

        assertEquals(accountA, result.snapshot().self().accountId());
        assertEquals(ParticipantSeat.A, result.snapshot().self().seat());
        assertEquals(accountB, result.snapshot().opponent().accountId());
        assertEquals(ParticipantSeat.B, result.snapshot().opponent().seat());
        assertEquals(2, result.replayEvents().size());
        assertEquals(2L, result.replayEvents().get(0).sequence());
        assertEquals(3L, result.replayEvents().get(1).sequence());
        assertEquals(1L, result.lastAcknowledgedSequence());
        assertFalse(result.recoveryEntered());
        assertEquals(NOW.plus(BattleRecoveryUseCase.DISCONNECT_GRACE), result.snapshot().disconnectGraceDeadline());
    }

    @Test
    void enterRecoveryWhenRequested() {
        RecoveryResult result = useCase.recover(
                new RecoveryCommand(battleId, 0L, true), actor(accountA));

        assertTrue(result.recoveryEntered());
        assertEquals(BattleState.RECOVERING, result.snapshot().state());
        assertEquals(3, result.replayEvents().size());
    }

    @Test
    void rejectsNonParticipant() {
        assertThrows(
                ObjectForbiddenException.class,
                () -> useCase.recover(
                        new RecoveryCommand(battleId, 0L, false), actor(UUID.randomUUID())));
    }

    @Test
    void emptyReplayWhenFullyAcknowledged() {
        RecoveryResult result = useCase.recover(
                new RecoveryCommand(battleId, 3L, false), actor(accountB));
        assertTrue(result.replayEvents().isEmpty());
        assertEquals(ParticipantSeat.B, result.snapshot().self().seat());
    }

    private BattleStateEvent event(long sequence, String type) {
        return new BattleStateEvent(
                UUID.randomUUID(),
                battleId,
                sequence,
                type,
                "{\"eventType\":\"" + type + "\"}",
                NOW.plusSeconds(sequence),
                UUID.randomUUID());
    }

    private BattleAggregate createBattle() {
        return BattleAggregate.createFromAcceptedMatch(
                battleId,
                UUID.randomUUID(),
                "en",
                UUID.randomUUID(),
                accountA,
                "Alpha",
                UUID.randomUUID(),
                accountB,
                "Bravo",
                UUID.randomUUID(),
                "battle-rules-v1",
                "peer-score-v1",
                "progression-v1",
                NOW,
                UUID.randomUUID());
    }

    private static ActorContext actor(UUID accountId) {
        return new ActorContext(UUID.randomUUID(), Optional.of(accountId), "127.0.0.1");
    }

    private static final class InMemoryAggregates implements BattleAggregatePort {
        private final Map<UUID, BattleAggregate> byId = new ConcurrentHashMap<>();

        void put(BattleAggregate a) {
            byId.put(a.battleId(), a);
        }

        @Override
        public Optional<BattleAggregate> findById(UUID battleId) {
            return Optional.ofNullable(byId.get(battleId));
        }

        @Override
        public void save(BattleAggregate aggregate) {
            byId.put(aggregate.battleId(), aggregate);
        }
    }

    private static final class InMemoryEvents implements BattleStateEventRepository {
        private final List<BattleStateEvent> all = new ArrayList<>();

        @Override
        public BattleStateEvent append(BattleStateEvent event) {
            all.add(event);
            return event;
        }

        @Override
        public Optional<BattleStateEvent> findByBattleAndSequence(UUID battleId, long sequence) {
            return all.stream()
                    .filter(e -> e.battleId().equals(battleId) && e.sequence() == sequence)
                    .findFirst();
        }

        @Override
        public List<BattleStateEvent> replayAfter(UUID battleId, long sequenceExclusive) {
            return all.stream()
                    .filter(e -> e.battleId().equals(battleId) && e.sequence() > sequenceExclusive)
                    .sorted(Comparator.comparingLong(BattleStateEvent::sequence))
                    .toList();
        }

        @Override
        public List<BattleStateEvent> findByCorrelationId(UUID correlationId) {
            return all.stream().filter(e -> e.correlationId().equals(correlationId)).toList();
        }
    }
}
