package com.minduel.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.application.AnswerTurnTimerService;
import com.minduel.battle.application.AnswerTurnTimerService.TickResult;
import com.minduel.battle.application.port.BattleAggregatePort;
import com.minduel.battle.application.port.BattleDeadlineStore;
import com.minduel.battle.application.port.BattleDeadlineStore.DeadlineRecord;
import com.minduel.battle.application.port.TimeoutCommandQueue;
import com.minduel.battle.application.port.TimeoutCommandQueue.TimeoutCommand;
import com.minduel.battle.domain.BattleAggregate;
import com.minduel.battle.domain.BattleCommand.AnswerCompleted;
import com.minduel.battle.domain.BattleCommand.AnswerStarted;
import com.minduel.battle.domain.BattleCommand.ConnectControl;
import com.minduel.battle.domain.BattleCommand.ConnectMedia;
import com.minduel.battle.domain.BattleCommand.SubmitPeerScore;
import com.minduel.battle.domain.BattleState;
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
 * Answer timeout: server records score 0 for unanswered speaker; opponent continues (ticket 1272 /
 * BR-044).
 */
final class AnswerTimeoutTest {
    private static final Instant T0 = Instant.parse("2026-07-22T13:00:00Z");

    private FixedTimeProvider clock;
    private InMemoryAggregates aggregates;
    private AnswerTurnTimerService timer;
    private UUID battleId;
    private UUID accountA;
    private UUID accountB;

    @BeforeEach
    void setUp() {
        clock = FixedTimeProvider.at(T0);
        aggregates = new InMemoryAggregates();
        InMemoryDeadlines deadlines = new InMemoryDeadlines();
        InMemoryQueue queue = new InMemoryQueue();
        timer = AnswerTurnTimerService.createForTests(clock, aggregates, deadlines, queue);
        battleId = UUID.randomUUID();
        accountA = UUID.fromString("11111111-1111-1111-1111-111111111111");
        accountB = UUID.fromString("22222222-2222-2222-2222-222222222222");
    }

    @Test
    void serverRecordsZeroForUnansweredSpeakerAndOpponentContinues() {
        BattleAggregate agg = activeWithFirstAnswerStarted();
        aggregates.put(agg);
        timer.openLease(battleId, 1, accountA, T0);

        clock.set(T0.plusSeconds(90));
        TickResult timeout = timer.tick(battleId, 1);
        assertTrue(timeout.timedOut());
        assertTrue(timeout.noAnswerScore0Recorded());
        assertEquals(0, timeout.scoreForSpeaker());

        BattleAggregate after = aggregates.findById(battleId).orElseThrow();
        // Listener (B) locked score 0 for speaker A
        Integer lockedByB =
                after.currentRoundRuntime().orElseThrow().lockedScores().get(accountB);
        assertEquals(0, lockedByB);
        assertEquals(
                RoundState.FIRST_SCORE,
                after.currentRoundRuntime().orElseThrow().roundState());
        assertEquals(BattleState.ACTIVE, after.state());

        // Opponent path continues: second speaker (B) still answers
        long seq = after.sequence();
        // Need to complete second half of round — first score already has B's 0; B answers
        UUID turn2 = UUID.randomUUID();
        after.answerStarted(new AnswerStarted(accountB, battleId, UUID.randomUUID(), seq, T0, 1, turn2));
        seq = after.sequence();
        after.answerCompleted(new AnswerCompleted(accountB, battleId, UUID.randomUUID(), seq, T0, 1, turn2));
        assertEquals(
                RoundState.SECOND_SCORE,
                after.currentRoundRuntime().orElseThrow().roundState());
        seq = after.sequence();
        after.submitPeerScore(new SubmitPeerScore(accountA, battleId, UUID.randomUUID(), seq, T0, 1, accountB, 8));
        assertEquals(
                RoundState.FAIRNESS, after.currentRoundRuntime().orElseThrow().roundState());
        // Score for A remains 0 from timeout path
        assertEquals(0, after.currentRoundRuntime().orElseThrow().lockedScores().get(accountB));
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
        agg.answerStarted(new AnswerStarted(accountA, battleId, UUID.randomUUID(), seq, T0, 1, UUID.randomUUID()));
        agg.pullEvents();
        assertEquals(
                RoundState.FIRST_ANSWER, agg.currentRoundRuntime().orElseThrow().roundState());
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
        public void cancel(UUID battleId, com.minduel.battle.application.BattleTimeoutKind kind, int roundNumber) {}

        @Override
        public void markEnqueued(UUID deadlineId) {}
    }

    private static final class InMemoryQueue implements TimeoutCommandQueue {
        private final Set<String> keys = ConcurrentHashMap.newKeySet();

        @Override
        public boolean enqueueIdempotent(TimeoutCommand command) {
            return keys.add(command.idempotencyKey());
        }
    }
}
