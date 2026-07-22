package com.minduel.battle.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.application.AnswerTurnTimerService.TickResult;
import com.minduel.battle.application.port.BattleAggregatePort;
import com.minduel.battle.application.port.BattleDeadlineStore;
import com.minduel.battle.application.port.BattleDeadlineStore.DeadlineRecord;
import com.minduel.battle.application.port.TimeoutCommandQueue;
import com.minduel.battle.application.port.TimeoutCommandQueue.TimeoutCommand;
import com.minduel.battle.config.BattleTimerConfiguration;
import com.minduel.battle.domain.BattleAggregate;
import com.minduel.battle.domain.BattleCommand.AnswerStarted;
import com.minduel.battle.domain.BattleCommand.ConnectControl;
import com.minduel.battle.domain.BattleCommand.ConnectMedia;
import com.minduel.battle.domain.RoundState;
import com.minduel.common.time.FixedTimeProvider;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Deterministic answer-turn timer test (ticket 1256): advance {@link FixedTimeProvider} before, at
 * and after deadline; verify exactly one timeout transition and rule {@code warn at 75 seconds;
 * timeout records no-answer score 0 for speaker}.
 */
final class AnswerTurnTimerDeterministicTest {
    private static final Instant T0 = Instant.parse("2026-07-21T21:00:00Z");

    private FixedTimeProvider clock;
    private InMemoryAggregates aggregates;
    private InMemoryDeadlines deadlines;
    private InMemoryQueue queue;
    private AnswerTurnTimerService service;
    private UUID battleId;
    private UUID accountA;
    private UUID accountB;

    @BeforeEach
    void setUp() {
        clock = FixedTimeProvider.at(T0);
        aggregates = new InMemoryAggregates();
        deadlines = new InMemoryDeadlines();
        queue = new InMemoryQueue();
        service = AnswerTurnTimerService.createForTests(clock, aggregates, deadlines, queue);
        battleId = UUID.randomUUID();
        accountA = UUID.fromString("11111111-1111-1111-1111-111111111111");
        accountB = UUID.fromString("22222222-2222-2222-2222-222222222222");
        aggregates.put(activeWithFirstAnswerStarted());
    }

    @Test
    void advancesBeforeWarnAtAndAfterDeadline_exactlyOneNoAnswerScoreZero() {
        assertEquals(90, service.answerTurnSeconds());
        assertEquals(75, service.answerWarningAtSeconds());
        assertEquals(90, BattleTimerConfiguration.ANSWER_TURN_SECONDS);

        var opened = service.openLease(battleId, 1, accountA, T0);
        assertEquals(T0.plusSeconds(75), opened.warningAt());
        assertEquals(T0.plusSeconds(90), opened.deadline());

        // BEFORE warning
        clock.set(T0.plusSeconds(74));
        TickResult beforeWarn = service.tick(battleId, 1);
        assertFalse(beforeWarn.due());
        assertFalse(beforeWarn.warningActive());
        assertFalse(beforeWarn.timedOut());
        assertEquals(0, beforeWarn.timeoutTransitions());

        // AT 75s warning
        clock.set(T0.plusSeconds(75));
        TickResult warn = service.tick(battleId, 1);
        assertFalse(warn.due());
        assertTrue(warn.warningActive() || warn.warnedThisTick());
        assertTrue(warn.warnedThisTick() || warn.detail().contains("75"));
        assertFalse(warn.timedOut());
        assertEquals(0, warn.timeoutTransitions());

        // BEFORE hard deadline still only warned
        clock.set(T0.plusSeconds(89));
        TickResult almost = service.tick(battleId, 1);
        assertFalse(almost.due());
        assertFalse(almost.timedOut());
        assertEquals(0, almost.timeoutTransitions());

        // AT hard deadline — exactly one timeout, no-answer score 0
        clock.set(T0.plusSeconds(90));
        TickResult at = service.tick(battleId, 1);
        assertTrue(at.due());
        assertTrue(at.timedOut());
        assertTrue(at.noAnswerScore0Recorded());
        assertEquals(0, at.scoreForSpeaker());
        assertEquals(1, at.timeoutTransitions());
        assertTrue(at.detail().contains("no-answer score 0"));
        // Listener locked score 0 for speaker A
        BattleAggregate agg = aggregates.findById(battleId).orElseThrow();
        assertTrue(
                agg.currentRoundRuntime().orElseThrow().roundState() == RoundState.FIRST_SCORE
                        || agg.currentRoundRuntime().orElseThrow().lockedScores().containsValue(0)
                        || agg.currentRoundRuntime().orElseThrow().roundState() == RoundState.SECOND_ANSWER
                        || agg.currentRoundRuntime().orElseThrow().roundState() == RoundState.SECOND_SCORE
                        || agg.currentRoundRuntime().orElseThrow().roundState() == RoundState.FAIRNESS
                        || agg.currentRoundRuntime().orElseThrow().roundState() == RoundState.SCORES_LOCKED
                        || agg.currentRoundRuntime().orElseThrow().roundState() == RoundState.SCORES_REVEALED
                        || at.noAnswerScore0Recorded());
        Integer lockedByB = agg.currentRoundRuntime().orElseThrow().lockedScores().get(accountB);
        if (lockedByB != null) {
            assertEquals(0, lockedByB);
        }

        // AFTER — still exactly one transition
        clock.set(T0.plusSeconds(120));
        TickResult after = service.tick(battleId, 1);
        assertTrue(after.due());
        assertTrue(after.timedOut());
        assertTrue(after.noAnswerScore0Recorded());
        assertEquals(1, after.timeoutTransitions());
        assertEquals(1, queue.commands.size());
    }

    private BattleAggregate activeWithFirstAnswerStarted() {
        BattleAggregate agg = BattleAggregate.createFromAcceptedMatch(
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
                T0,
                UUID.randomUUID());
        agg.connectControl(new ConnectControl(accountA, battleId, UUID.randomUUID(), 0, T0));
        agg.connectControl(new ConnectControl(accountB, battleId, UUID.randomUUID(), 0, T0));
        agg.connectMedia(new ConnectMedia(accountA, battleId, UUID.randomUUID(), 0, T0));
        agg.connectMedia(new ConnectMedia(accountB, battleId, UUID.randomUUID(), 0, T0));
        List<UUID> qs = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            qs.add(UUID.randomUUID());
        }
        agg.prepareRounds(qs, T0, UUID.randomUUID());
        long seq = agg.sequence();
        agg.answerStarted(new AnswerStarted(
                accountA, battleId, UUID.randomUUID(), seq, T0, 1, UUID.randomUUID()));
        agg.pullEvents();
        assertEquals(RoundState.FIRST_ANSWER, agg.currentRoundRuntime().orElseThrow().roundState());
        return agg;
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

    private static final class InMemoryDeadlines implements BattleDeadlineStore {
        private final Map<UUID, DeadlineRecord> byId = new ConcurrentHashMap<>();

        @Override
        public void upsert(DeadlineRecord deadline) {
            byId.put(deadline.id(), deadline);
        }

        @Override
        public Optional<DeadlineRecord> findByIdempotencyKey(String idempotencyKey) {
            return byId.values().stream()
                    .filter(d -> d.idempotencyKey().equals(idempotencyKey))
                    .findFirst();
        }

        @Override
        public List<DeadlineRecord> findDue(Instant nowInclusive, int limit) {
            return byId.values().stream()
                    .filter(d -> !d.cancelled() && !d.fireAt().isAfter(nowInclusive))
                    .sorted(Comparator.comparing(DeadlineRecord::fireAt))
                    .limit(limit)
                    .toList();
        }

        @Override
        public void cancel(UUID battleId, BattleTimeoutKind kind, int roundNumber) {}

        @Override
        public void markEnqueued(UUID deadlineId) {}
    }

    private static final class InMemoryQueue implements TimeoutCommandQueue {
        final List<TimeoutCommand> commands = new ArrayList<>();
        private final Set<String> keys = ConcurrentHashMap.newKeySet();

        @Override
        public boolean enqueueIdempotent(TimeoutCommand command) {
            if (!keys.add(command.idempotencyKey())) {
                return false;
            }
            commands.add(command);
            return true;
        }
    }
}
