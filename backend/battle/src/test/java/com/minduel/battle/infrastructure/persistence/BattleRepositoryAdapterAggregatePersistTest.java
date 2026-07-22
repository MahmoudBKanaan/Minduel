package com.minduel.battle.infrastructure.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.domain.Battle;
import com.minduel.battle.domain.BattleStateEvent;
import com.minduel.battle.infrastructure.persistence.BattleRepositoryAdapter.AggregatePersistCommand;
import com.minduel.battle.infrastructure.persistence.BattleRepositoryAdapter.AggregatePersistResult;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for optimistic-lock + state-event append in one logical transaction path of
 * {@link BattleRepositoryAdapter}.
 */
final class BattleRepositoryAdapterAggregatePersistTest {
    private static final Instant NOW = Instant.parse("2026-07-21T19:00:00Z");

    private FakeBattles battles;
    private FakeEvents events;
    private BattleRepositoryAdapter adapter;
    private UUID battleId;

    @BeforeEach
    void setUp() {
        battles = new FakeBattles();
        events = new FakeEvents();
        adapter = new BattleRepositoryAdapter(battles, events);
        battleId = UUID.randomUUID();
        battles.entities.put(
                battleId,
                new BattleEntity(
                        battleId,
                        UUID.randomUUID(),
                        "en",
                        UUID.randomUUID(),
                        "RESERVED",
                        0,
                        1L,
                        0L,
                        "battle-rules-v1",
                        "peer-score-v1",
                        "progression-v1",
                        NOW,
                        null,
                        null,
                        null));
    }

    @Test
    void persistAppliesOptimisticLockAndAppendsEventsInOnePath() {
        BattleStateEvent e1 = stateEvent(2, "CONTROL_CONNECTED");
        BattleStateEvent e2 = stateEvent(3, "MEDIA_CONNECTED");

        AggregatePersistResult result = adapter.persistAggregateState(new AggregatePersistCommand(
                battleId,
                0L,
                1L,
                "RESERVED",
                "CONNECTING_CONTROL",
                0,
                3L,
                null,
                null,
                null,
                List.of(e1, e2)));

        assertTrue(result.applied());
        assertEquals(2, result.eventsAppended());
        assertEquals(3L, result.nextSequence());
        assertEquals(2, events.saved.size());
        BattleEntity stored = battles.entities.get(battleId);
        assertEquals("CONNECTING_CONTROL", stored.getState());
        assertEquals(3L, stored.getSequence());
        assertEquals(1L, stored.getVersion());
    }

    @Test
    void persistRejectsStaleVersionWithoutAppendingEvents() {
        AggregatePersistResult result = adapter.persistAggregateState(new AggregatePersistCommand(
                battleId,
                99L, // wrong version
                1L,
                "RESERVED",
                "CONNECTING_CONTROL",
                0,
                2L,
                null,
                null,
                null,
                List.of(stateEvent(2, "CONTROL_CONNECTED"))));

        assertFalse(result.applied());
        assertEquals(0, result.eventsAppended());
        assertTrue(events.saved.isEmpty());
        assertEquals("RESERVED", battles.entities.get(battleId).getState());
    }

    @Test
    void loadWithOptimisticTokenReturnsCurrentRow() {
        Optional<Battle> loaded = adapter.loadWithOptimisticToken(battleId);
        assertTrue(loaded.isPresent());
        assertEquals(0L, loaded.get().version());
        assertEquals(1L, loaded.get().sequence());
    }

    @Test
    void requiresStateEventRepositoryForAggregatePersist() {
        BattleRepositoryAdapter noEvents = new BattleRepositoryAdapter(battles);
        assertThrows(
                IllegalStateException.class,
                () -> noEvents.persistAggregateState(new AggregatePersistCommand(
                        battleId,
                        0L,
                        1L,
                        "RESERVED",
                        "ACTIVE",
                        1,
                        2L,
                        NOW,
                        null,
                        null,
                        List.of())));
    }

    private BattleStateEvent stateEvent(long sequence, String type) {
        return new BattleStateEvent(
                UUID.randomUUID(),
                battleId,
                sequence,
                type,
                "{\"type\":\"" + type + "\"}",
                NOW,
                UUID.randomUUID());
    }

    private static final class FakeBattles implements SpringDataBattleRepository {
        final Map<UUID, BattleEntity> entities = new ConcurrentHashMap<>();
        final AtomicInteger transitions = new AtomicInteger();

        @Override
        public BattleEntity saveAndFlush(BattleEntity battle) {
            entities.put(battle.getId(), battle);
            return battle;
        }

        @Override
        public Optional<BattleEntity> findById(UUID id) {
            return Optional.ofNullable(entities.get(id));
        }

        @Override
        public Optional<BattleEntity> findByMatchReservationId(UUID matchReservationId) {
            return entities.values().stream()
                    .filter(e -> e.getMatchReservationId().equals(matchReservationId))
                    .findFirst();
        }

        @Override
        public int transitionIfCurrent(
                UUID id,
                long expectedVersion,
                long expectedSequence,
                String expectedState,
                String nextState,
                int currentRound,
                long nextSequence,
                Instant startedAt,
                Instant completedAt,
                String terminationReason) {
            BattleEntity current = entities.get(id);
            if (current == null
                    || current.getVersion() != expectedVersion
                    || current.getSequence() != expectedSequence
                    || !current.getState().equals(expectedState)
                    || nextSequence <= current.getSequence()) {
                return 0;
            }
            transitions.incrementAndGet();
            entities.put(
                    id,
                    new BattleEntity(
                            current.getId(),
                            current.getMatchReservationId(),
                            current.getLanguage(),
                            current.getCompetitionVersionId(),
                            nextState,
                            currentRound,
                            nextSequence,
                            current.getVersion() + 1,
                            current.getBattleRuleVersion(),
                            current.getScoringRuleVersion(),
                            current.getProgressionRuleVersion(),
                            current.getCreatedAt(),
                            startedAt != null ? startedAt : current.getStartedAt(),
                            completedAt,
                            terminationReason));
            return 1;
        }
    }

    private static final class FakeEvents implements SpringDataBattleStateEventRepository {
        final List<BattleStateEventEntity> saved = new ArrayList<>();

        @Override
        public BattleStateEventEntity saveAndFlush(BattleStateEventEntity event) {
            saved.add(event);
            return event;
        }

        @Override
        public Optional<BattleStateEventEntity> findByBattleIdAndSequence(UUID battleId, long sequence) {
            return saved.stream()
                    .filter(e -> e.getBattleId().equals(battleId) && e.getSequence() == sequence)
                    .findFirst();
        }

        @Override
        public List<BattleStateEventEntity> findByBattleIdAndSequenceGreaterThanOrderBySequenceAsc(
                UUID battleId, long sequence) {
            return saved.stream()
                    .filter(e -> e.getBattleId().equals(battleId) && e.getSequence() > sequence)
                    .toList();
        }

        @Override
        public List<BattleStateEventEntity> findByCorrelationIdOrderByOccurredAtAsc(UUID correlationId) {
            return saved.stream().filter(e -> e.getCorrelationId().equals(correlationId)).toList();
        }
    }
}
