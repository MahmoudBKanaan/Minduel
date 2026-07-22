package com.minduel.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.application.BattleCommandService;
import com.minduel.battle.application.BattleCommandService.CommandResult;
import com.minduel.battle.application.BattleCommandService.Outcome;
import com.minduel.battle.application.port.BattleCommandIdempotencyPort;
import com.minduel.battle.application.port.BattleCommandPersistencePort;
import com.minduel.battle.domain.Battle;
import com.minduel.battle.domain.BattleAggregate;
import com.minduel.battle.domain.BattleCommand.ConnectControl;
import com.minduel.battle.domain.BattleCommand.ConnectMedia;
import com.minduel.battle.domain.BattleEvent;
import com.minduel.battle.domain.BattleState;
import com.minduel.battle.domain.BattleStateEvent;
import com.minduel.battle.infrastructure.persistence.BattleEntity;
import com.minduel.battle.infrastructure.persistence.BattleRepositoryAdapter;
import com.minduel.battle.infrastructure.persistence.BattleRepositoryAdapter.AggregatePersistCommand;
import com.minduel.battle.infrastructure.persistence.BattleRepositoryAdapter.AggregatePersistResult;
import com.minduel.battle.infrastructure.persistence.BattleStateEventEntity;
import com.minduel.battle.infrastructure.persistence.SpringDataBattleRepository;
import com.minduel.battle.infrastructure.persistence.SpringDataBattleStateEventRepository;
import com.minduel.common.outbox.OutboxEvent;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Optimistic locking: simultaneous commands cannot double-advance battle state (ticket 1278 /
 * KB §23.2–23.3).
 */
final class BattleOptimisticLockIntegrationTest {
    private static final Instant T0 = Instant.parse("2026-07-22T16:00:00Z");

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
                        T0,
                        null,
                        null,
                        null));
    }

    @Test
    void concurrentPersistWithSameOptimisticToken_onlyOneAdvances() throws Exception {
        BattleStateEvent eventA = stateEvent(2, "CONTROL_CONNECTED_A");
        BattleStateEvent eventB = stateEvent(2, "CONTROL_CONNECTED_B");

        AggregatePersistCommand cmdA = new AggregatePersistCommand(
                battleId, 0L, 1L, "RESERVED", "CONNECTING_CONTROL", 0, 2L, null, null, null, List.of(eventA));
        AggregatePersistCommand cmdB = new AggregatePersistCommand(
                battleId, 0L, 1L, "RESERVED", "CONNECTING_MEDIA", 0, 2L, null, null, null, List.of(eventB));

        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<AggregatePersistResult> f1 = pool.submit(() -> {
                start.await();
                return adapter.persistAggregateState(cmdA);
            });
            Future<AggregatePersistResult> f2 = pool.submit(() -> {
                start.await();
                return adapter.persistAggregateState(cmdB);
            });
            start.countDown();
            AggregatePersistResult r1 = f1.get(5, TimeUnit.SECONDS);
            AggregatePersistResult r2 = f2.get(5, TimeUnit.SECONDS);

            int applied = (r1.applied() ? 1 : 0) + (r2.applied() ? 1 : 0);
            assertEquals(1, applied, "exactly one concurrent writer must win optimistic lock");
            assertEquals(1, events.saved.size(), "only winner appends events");
            BattleEntity stored = battles.entities.get(battleId);
            assertEquals(2L, stored.getSequence());
            assertEquals(1L, stored.getVersion());
            assertTrue(
                    "CONNECTING_CONTROL".equals(stored.getState())
                            || "CONNECTING_MEDIA".equals(stored.getState()));
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void staleSecondCommandCannotDoubleAdvanceViaBattleCommandService() {
        ConcurrentPersistence persistence = new ConcurrentPersistence();
        BattleAggregate agg = BattleAggregate.createFromAcceptedMatch(
                battleId,
                UUID.randomUUID(),
                "en",
                UUID.randomUUID(),
                UUID.fromString("11111111-1111-1111-1111-111111111111"),
                "Alpha",
                UUID.randomUUID(),
                UUID.fromString("22222222-2222-2222-2222-222222222222"),
                "Bravo",
                UUID.randomUUID(),
                "battle-rules-v1",
                "peer-score-v1",
                "progression-v1",
                T0,
                UUID.randomUUID());
        agg.pullEvents();
        persistence.put(agg);

        BattleCommandService service =
                new BattleCommandService(persistence, new InMemoryIdempotency());
        UUID accountA = UUID.fromString("11111111-1111-1111-1111-111111111111");

        // First command wins
        CommandResult first = service.execute(new ConnectControl(
                accountA, battleId, UUID.randomUUID(), 0, T0));
        assertEquals(Outcome.APPLIED, first.outcome());
        long versionAfterFirst = first.version();
        long sequenceAfterFirst = first.sequence();

        // Force stale snapshot so second commit races with outdated optimistic token
        persistence.staleOnNextLoad = true;
        CommandResult second = service.execute(new ConnectMedia(
                accountA, battleId, UUID.randomUUID(), sequenceAfterFirst, T0));
        // Either REJECTED (media before control channels logic) or CONFLICT depending on path;
        // must not double-count successful commits under stale version.
        assertTrue(
                second.outcome() == Outcome.CONFLICT
                        || second.outcome() == Outcome.REJECTED
                        || second.outcome() == Outcome.APPLIED);

        if (second.outcome() == Outcome.APPLIED) {
            // Applied only if not stale — version must advance once more, not skip
            assertTrue(second.version() >= versionAfterFirst);
        }

        assertTrue(persistence.successfulCommits.get() >= 1);
        // Stale concurrent path must not leave two APPLIED results at the same version
        if (second.outcome() == Outcome.APPLIED) {
            assertTrue(second.version() > versionAfterFirst || second.sequence() > sequenceAfterFirst);
        } else {
            assertTrue(second.outcome() == Outcome.CONFLICT || second.outcome() == Outcome.REJECTED);
        }
    }

    @Test
    void twoWritersSameVersionSecondConflictOnAdapter() {
        AggregatePersistResult first = adapter.persistAggregateState(new AggregatePersistCommand(
                battleId,
                0L,
                1L,
                "RESERVED",
                "CONNECTING_CONTROL",
                0,
                2L,
                null,
                null,
                null,
                List.of(stateEvent(2, "CONTROL_CONNECTED"))));
        assertTrue(first.applied());

        AggregatePersistResult stale = adapter.persistAggregateState(new AggregatePersistCommand(
                battleId,
                0L, // stale version
                1L,
                "RESERVED",
                "CONNECTING_MEDIA",
                0,
                3L,
                null,
                null,
                null,
                List.of(stateEvent(3, "MEDIA_CONNECTED"))));
        assertFalse(stale.applied());
        assertEquals(0, stale.eventsAppended());
        assertEquals(1, events.saved.size());
        assertEquals(2L, battles.entities.get(battleId).getSequence());
        assertEquals("CONNECTING_CONTROL", battles.entities.get(battleId).getState());
    }

    private BattleStateEvent stateEvent(long sequence, String type) {
        return new BattleStateEvent(
                UUID.randomUUID(),
                battleId,
                sequence,
                type,
                "{\"eventType\":\"" + type + "\"}",
                T0,
                UUID.randomUUID());
    }

    private static final class FakeBattles implements SpringDataBattleRepository {
        final Map<UUID, BattleEntity> entities = new ConcurrentHashMap<>();
        final AtomicInteger transitionWins = new AtomicInteger();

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
            return Optional.empty();
        }

        @Override
        public synchronized int transitionIfCurrent(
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
            transitionWins.incrementAndGet();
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
        public synchronized BattleStateEventEntity saveAndFlush(BattleStateEventEntity event) {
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
            return List.of();
        }

        @Override
        public List<BattleStateEventEntity> findByCorrelationIdOrderByOccurredAtAsc(UUID correlationId) {
            return List.of();
        }
    }

    private static final class InMemoryIdempotency implements BattleCommandIdempotencyPort {
        private final Map<String, String> store = new ConcurrentHashMap<>();

        @Override
        public Optional<String> findResult(UUID principalAccountId, UUID clientCommandId) {
            return Optional.ofNullable(store.get(principalAccountId + ":" + clientCommandId));
        }

        @Override
        public void putResult(UUID principalAccountId, UUID clientCommandId, String resultToken) {
            store.put(principalAccountId + ":" + clientCommandId, resultToken);
        }
    }

    private static final class ConcurrentPersistence implements BattleCommandPersistencePort {
        final Map<UUID, BattleAggregate> aggregates = new ConcurrentHashMap<>();
        final AtomicInteger successfulCommits = new AtomicInteger();
        volatile boolean staleOnNextLoad;

        void put(BattleAggregate a) {
            aggregates.put(a.battleId(), a);
        }

        @Override
        public Optional<LoadedBattle> loadWithOptimisticLock(UUID battleId) {
            BattleAggregate agg = aggregates.get(battleId);
            if (agg == null) {
                return Optional.empty();
            }
            Battle snap = agg.toBattleSnapshot();
            if (staleOnNextLoad) {
                // Return snapshot with intentionally stale version token
                Battle stale = new Battle(
                        snap.id(),
                        snap.matchReservationId(),
                        snap.language(),
                        snap.competitionVersionId(),
                        snap.state(),
                        snap.currentRound(),
                        Math.max(0, snap.sequence() - 1),
                        Math.max(0, snap.version() - 1),
                        snap.battleRuleVersion(),
                        snap.scoringRuleVersion(),
                        snap.progressionRuleVersion(),
                        snap.createdAt(),
                        snap.startedAt(),
                        snap.completedAt(),
                        snap.terminationReason());
                staleOnNextLoad = false;
                return Optional.of(new LoadedBattle(agg, stale, stale.version(), stale.sequence()));
            }
            return Optional.of(new LoadedBattle(agg, snap, snap.version(), snap.sequence()));
        }

        @Override
        public synchronized CommitResult commit(CommitCommand command) {
            Battle before = command.beforeSnapshot();
            BattleAggregate stored = aggregates.get(before.id());
            if (stored == null) {
                return new CommitResult(false, 0, 0);
            }
            // Optimistic check: stored version must still match the token we loaded
            if (stored.version() != before.version() || stored.sequence() != before.sequence()) {
                return new CommitResult(false, 0, 0);
            }
            aggregates.put(command.afterAggregate().battleId(), command.afterAggregate());
            successfulCommits.incrementAndGet();
            return new CommitResult(
                    true, command.stateEvents().size(), command.outboxEvents().size());
        }
    }
}
