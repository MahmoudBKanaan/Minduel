package com.minduel.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.application.ActorContext;
import com.minduel.battle.application.DiscussionSoftTimerService;
import com.minduel.battle.application.DiscussionSoftTimerService.TickResult;
import com.minduel.battle.application.HandleDiscussionReadyUseCase;
import com.minduel.battle.application.HandleDiscussionReadyUseCase.DiscussionReadyCommand;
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
import com.minduel.battle.domain.BattleCommand.FairnessVerdict;
import com.minduel.battle.domain.BattleCommand.SubmitFairnessResponse;
import com.minduel.battle.domain.BattleCommand.SubmitPeerScore;
import com.minduel.battle.domain.BattleRound;
import com.minduel.battle.domain.BattleRoundRepository;
import com.minduel.battle.domain.RoundState;
import com.minduel.common.time.FixedTimeProvider;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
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
 * Discussion timer: early ready, one-sided ready, mutual extension, hard maximum 180s (ticket 1275 /
 * KB §14.2).
 */
final class DiscussionTimerTest {
    private static final Instant T0 = Instant.parse("2026-07-22T14:30:00Z");

    private FixedTimeProvider clock;
    private InMemoryAggregates aggregates;
    private InMemoryRounds rounds;
    private DiscussionSoftTimerService softTimer;
    private HandleDiscussionReadyUseCase discussionReady;
    private UUID battleId;
    private UUID accountA;
    private UUID accountB;

    @BeforeEach
    void setUp() {
        clock = FixedTimeProvider.at(T0);
        aggregates = new InMemoryAggregates();
        rounds = new InMemoryRounds();
        softTimer = DiscussionSoftTimerService.createForTests(
                clock, aggregates, new InMemoryDeadlines(), new InMemoryQueue());
        Clock fixed = Clock.fixed(T0, ZoneOffset.UTC);
        discussionReady = new HandleDiscussionReadyUseCase(aggregates, rounds, fixed);
        battleId = UUID.randomUUID();
        accountA = UUID.fromString("11111111-1111-1111-1111-111111111111");
        accountB = UUID.fromString("22222222-2222-2222-2222-222222222222");
        aggregates.put(activeInDiscussion());
    }

    @Test
    void earlyReadyEndsDiscussionBeforeSoftDeadline() {
        BattleAggregate agg = aggregates.findById(battleId).orElseThrow();
        assertEquals(
                RoundState.DISCUSSION, agg.currentRoundRuntime().orElseThrow().roundState());

        // Both ready early (before 60s soft timer)
        clock.set(T0.plusSeconds(10));
        var resultA = discussionReady.handle(
                new DiscussionReadyCommand(battleId, 1, true, false, UUID.randomUUID(), agg.sequence()),
                actor(accountA));
        assertTrue(resultA.actorReady());
        assertEquals(RoundState.READINESS, resultA.roundState());

        agg = aggregates.findById(battleId).orElseThrow();
        var resultB = discussionReady.handle(
                new DiscussionReadyCommand(battleId, 1, true, false, UUID.randomUUID(), agg.sequence()),
                actor(accountB));
        assertTrue(resultB.actorReady());
        assertEquals(2, resultB.readinessCount());
        assertFalse(resultB.mutualExtensionApplied());
    }

    @Test
    void oneSidedReadyDoesNotAdvanceAlone() {
        BattleAggregate agg = aggregates.findById(battleId).orElseThrow();
        var result = discussionReady.handle(
                new DiscussionReadyCommand(battleId, 1, true, false, UUID.randomUUID(), agg.sequence()),
                actor(accountA));
        assertTrue(result.actorReady());
        assertEquals(1, result.readinessCount());
        assertEquals(RoundState.READINESS, result.roundState());
        // Only one seat ready — soft timer would still apply for advancement without both
        softTimer.openLease(battleId, 1, T0);
        clock.set(T0.plusSeconds(30));
        TickResult mid = softTimer.tick(battleId, 1);
        assertFalse(mid.timedOut());
        assertFalse(mid.mutualExtensionApplied());
    }

    @Test
    void mutualExtensionMovesDeadlineToHardMaximum180() {
        softTimer.openLease(battleId, 1, T0);
        Instant afterOne = softTimer.requestExtension(battleId, 1, accountA);
        assertEquals(T0.plusSeconds(60), afterOne);
        assertFalse(softTimer.lease(battleId, 1).orElseThrow().mutualExtensionApplied());

        Instant afterBoth = softTimer.requestExtension(battleId, 1, accountB);
        assertEquals(T0.plusSeconds(180), afterBoth);
        assertTrue(softTimer.lease(battleId, 1).orElseThrow().mutualExtensionApplied());

        clock.set(T0.plusSeconds(60));
        assertFalse(softTimer.tick(battleId, 1).timedOut());

        clock.set(T0.plusSeconds(179));
        assertFalse(softTimer.tick(battleId, 1).timedOut());

        clock.set(T0.plusSeconds(180));
        TickResult hard = softTimer.tick(battleId, 1);
        assertTrue(hard.timedOut());
        assertTrue(hard.mutualExtensionApplied());
        assertEquals(1, hard.timeoutTransitions());
        assertEquals(T0.plusSeconds(180), hard.effectiveDeadline());
    }

    @Test
    void softDeadlineWithoutExtensionTimesOutOnceAt60() {
        softTimer.openLease(battleId, 1, T0);
        clock.set(T0.plusSeconds(60));
        TickResult at = softTimer.tick(battleId, 1);
        assertTrue(at.timedOut());
        assertFalse(at.mutualExtensionApplied());
        assertEquals(1, at.timeoutTransitions());

        clock.set(T0.plusSeconds(90));
        assertEquals(1, softTimer.tick(battleId, 1).timeoutTransitions());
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
        agg.submitPeerScore(new SubmitPeerScore(accountB, battleId, UUID.randomUUID(), seq, T0, 1, accountA, 5));
        seq = agg.sequence();
        UUID t2 = UUID.randomUUID();
        agg.answerStarted(new AnswerStarted(accountB, battleId, UUID.randomUUID(), seq, T0, 1, t2));
        seq = agg.sequence();
        agg.answerCompleted(new AnswerCompleted(accountB, battleId, UUID.randomUUID(), seq, T0, 1, t2));
        seq = agg.sequence();
        agg.submitPeerScore(new SubmitPeerScore(accountA, battleId, UUID.randomUUID(), seq, T0, 1, accountB, 6));
        seq = agg.sequence();
        agg.submitFairnessResponse(
                new SubmitFairnessResponse(accountA, battleId, UUID.randomUUID(), seq, T0, 1, FairnessVerdict.FAIR));
        seq = agg.sequence();
        agg.submitFairnessResponse(
                new SubmitFairnessResponse(accountB, battleId, UUID.randomUUID(), seq, T0, 1, FairnessVerdict.FAIR));
        agg.pullEvents();
        assertEquals(
                RoundState.DISCUSSION, agg.currentRoundRuntime().orElseThrow().roundState());
        return agg;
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

    private static final class InMemoryRounds implements BattleRoundRepository {
        private final Map<UUID, BattleRound> byId = new ConcurrentHashMap<>();

        @Override
        public BattleRound create(BattleRound round) {
            byId.put(round.id(), round);
            return round;
        }

        @Override
        public Optional<BattleRound> findByBattleAndRoundNumber(UUID battleId, int roundNumber) {
            return Optional.empty();
        }

        @Override
        public List<BattleRound> findBattleRounds(UUID battleId) {
            return List.of();
        }

        @Override
        public boolean transition(
                UUID roundId,
                String expectedState,
                String nextState,
                Instant startedAt,
                Instant completedAt,
                Instant answerDeadline,
                Instant scoreDeadline,
                Instant fairnessDeadline,
                Instant discussionDeadline,
                Instant readinessDeadline) {
            return true;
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
