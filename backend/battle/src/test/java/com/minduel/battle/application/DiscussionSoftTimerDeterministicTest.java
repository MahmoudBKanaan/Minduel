package com.minduel.battle.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.application.DiscussionSoftTimerService.TickResult;
import com.minduel.battle.application.port.BattleAggregatePort;
import com.minduel.battle.application.port.BattleDeadlineStore;
import com.minduel.battle.application.port.BattleDeadlineStore.DeadlineRecord;
import com.minduel.battle.application.port.TimeoutCommandQueue;
import com.minduel.battle.application.port.TimeoutCommandQueue.TimeoutCommand;
import com.minduel.battle.config.BattleTimerConfiguration;
import com.minduel.battle.domain.BattleAggregate;
import com.minduel.battle.domain.BattleCommand.AnswerCompleted;
import com.minduel.battle.domain.BattleCommand.AnswerStarted;
import com.minduel.battle.domain.BattleCommand.ConnectControl;
import com.minduel.battle.domain.BattleCommand.ConnectMedia;
import com.minduel.battle.domain.BattleCommand.FairnessVerdict;
import com.minduel.battle.domain.BattleCommand.SubmitFairnessResponse;
import com.minduel.battle.domain.BattleCommand.SubmitPeerScore;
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
 * Deterministic discussion soft timer test (ticket 1262): advance {@link FixedTimeProvider} before,
 * at and after deadline; verify exactly one timeout transition and rule {@code allow mutual
 * extension to absolute maximum 180 seconds}.
 */
final class DiscussionSoftTimerDeterministicTest {
    private static final Instant T0 = Instant.parse("2026-07-21T22:00:00Z");

    private FixedTimeProvider clock;
    private InMemoryAggregates aggregates;
    private InMemoryDeadlines deadlines;
    private InMemoryQueue queue;
    private DiscussionSoftTimerService service;
    private UUID battleId;
    private UUID accountA;
    private UUID accountB;

    @BeforeEach
    void setUp() {
        clock = FixedTimeProvider.at(T0);
        aggregates = new InMemoryAggregates();
        deadlines = new InMemoryDeadlines();
        queue = new InMemoryQueue();
        service = DiscussionSoftTimerService.createForTests(clock, aggregates, deadlines, queue);
        battleId = UUID.randomUUID();
        accountA = UUID.fromString("11111111-1111-1111-1111-111111111111");
        accountB = UUID.fromString("22222222-2222-2222-2222-222222222222");
        aggregates.put(activeInDiscussion());
    }

    @Test
    void softDeadlineWithoutExtension_exactlyOneTimeout() {
        assertEquals(60, service.discussionSoftSeconds());
        assertEquals(180, service.discussionMaxSeconds());

        var opened = service.openLease(battleId, 1, T0);
        assertEquals(T0.plusSeconds(60), opened.softDeadline());
        assertEquals(T0.plusSeconds(180), opened.maxDeadline());
        assertEquals(T0.plusSeconds(60), opened.effectiveDeadline());

        clock.set(T0.plusSeconds(59));
        TickResult before = service.tick(battleId, 1);
        assertFalse(before.due());
        assertFalse(before.timedOut());
        assertEquals(0, before.timeoutTransitions());

        clock.set(T0.plusSeconds(60));
        TickResult at = service.tick(battleId, 1);
        assertTrue(at.due());
        assertTrue(at.timedOut());
        assertFalse(at.mutualExtensionApplied());
        assertEquals(1, at.timeoutTransitions());
        assertTrue(at.detail().toLowerCase().contains("180"));

        clock.set(T0.plusSeconds(120));
        TickResult after = service.tick(battleId, 1);
        assertEquals(1, after.timeoutTransitions());
        assertEquals(1, queue.commands.size());
    }

    @Test
    void mutualExtensionMovesDeadlineToAbsoluteMaximum180_exactlyOneTimeout() {
        service.openLease(battleId, 1, T0);
        Instant extendedA = service.requestExtension(battleId, 1, accountA);
        assertEquals(T0.plusSeconds(60), extendedA); // not mutual yet
        Instant extended = service.requestExtension(battleId, 1, accountB);
        assertEquals(T0.plusSeconds(180), extended);
        assertTrue(service.lease(battleId, 1).orElseThrow().mutualExtensionApplied());
        assertEquals(180, BattleTimerConfiguration.DISCUSSION_MAX_SECONDS);

        // Soft time passes without timeout because effective is 180
        clock.set(T0.plusSeconds(60));
        TickResult atSoft = service.tick(battleId, 1);
        assertFalse(atSoft.due());
        assertFalse(atSoft.timedOut());
        assertTrue(atSoft.mutualExtensionApplied());
        assertEquals(0, atSoft.timeoutTransitions());

        // Before max
        clock.set(T0.plusSeconds(179));
        assertFalse(service.tick(battleId, 1).timedOut());

        // At absolute maximum 180
        clock.set(T0.plusSeconds(180));
        TickResult atMax = service.tick(battleId, 1);
        assertTrue(atMax.due());
        assertTrue(atMax.timedOut());
        assertTrue(atMax.mutualExtensionApplied());
        assertEquals(1, atMax.timeoutTransitions());
        assertEquals(T0.plusSeconds(180), atMax.effectiveDeadline());

        clock.set(T0.plusSeconds(200));
        assertEquals(1, service.tick(battleId, 1).timeoutTransitions());
    }

    private BattleAggregate activeInDiscussion() {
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
        UUID t1 = UUID.randomUUID();
        agg.answerStarted(new AnswerStarted(accountA, battleId, UUID.randomUUID(), seq, T0, 1, t1));
        seq = agg.sequence();
        agg.answerCompleted(new AnswerCompleted(accountA, battleId, UUID.randomUUID(), seq, T0, 1, t1));
        seq = agg.sequence();
        agg.submitPeerScore(new SubmitPeerScore(
                accountB, battleId, UUID.randomUUID(), seq, T0, 1, accountA, 5));
        seq = agg.sequence();
        UUID t2 = UUID.randomUUID();
        agg.answerStarted(new AnswerStarted(accountB, battleId, UUID.randomUUID(), seq, T0, 1, t2));
        seq = agg.sequence();
        agg.answerCompleted(new AnswerCompleted(accountB, battleId, UUID.randomUUID(), seq, T0, 1, t2));
        seq = agg.sequence();
        agg.submitPeerScore(new SubmitPeerScore(
                accountA, battleId, UUID.randomUUID(), seq, T0, 1, accountB, 6));
        seq = agg.sequence();
        agg.submitFairnessResponse(new SubmitFairnessResponse(
                accountA, battleId, UUID.randomUUID(), seq, T0, 1, FairnessVerdict.FAIR));
        seq = agg.sequence();
        agg.submitFairnessResponse(new SubmitFairnessResponse(
                accountB, battleId, UUID.randomUUID(), seq, T0, 1, FairnessVerdict.FAIR));
        agg.pullEvents();
        assertEquals(RoundState.DISCUSSION, agg.currentRoundRuntime().orElseThrow().roundState());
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
