package com.minduel.battle.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.application.BattleTimeoutHandler.Outcome;
import com.minduel.battle.application.BattleTimeoutHandler.TimeoutResult;
import com.minduel.battle.application.port.BattleAggregatePort;
import com.minduel.battle.application.port.TimeoutCommandQueue.TimeoutCommand;
import com.minduel.battle.domain.BattleAggregate;
import com.minduel.battle.domain.BattleCommand.AnswerCompleted;
import com.minduel.battle.domain.BattleCommand.AnswerStarted;
import com.minduel.battle.domain.BattleCommand.ConnectControl;
import com.minduel.battle.domain.BattleCommand.ConnectMedia;
import com.minduel.battle.domain.BattleCommand.DiscussionReady;
import com.minduel.battle.domain.BattleCommand.FairnessVerdict;
import com.minduel.battle.domain.BattleCommand.SubmitFairnessResponse;
import com.minduel.battle.domain.BattleCommand.SubmitPeerScore;
import com.minduel.battle.domain.BattleRound;
import com.minduel.battle.domain.BattleRoundRepository;
import com.minduel.battle.domain.BattleState;
import com.minduel.battle.domain.RoundState;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

final class BattleTimeoutHandlerTest {
    private static final Instant NOW = Instant.parse("2026-07-21T19:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private InMemoryAggregates aggregates;
    private HandleNextRoundReadyUseCase nextRound;
    private BattleTimeoutHandler handler;
    private UUID battleId;
    private UUID accountA;
    private UUID accountB;
    private UUID correlation;

    @BeforeEach
    void setUp() {
        aggregates = new InMemoryAggregates();
        InMemoryRounds rounds = new InMemoryRounds();
        nextRound = new HandleNextRoundReadyUseCase(aggregates, rounds, CLOCK);
        handler = new BattleTimeoutHandler(aggregates, nextRound, CLOCK);
        battleId = UUID.randomUUID();
        accountA = UUID.fromString("11111111-1111-1111-1111-111111111111");
        accountB = UUID.fromString("22222222-2222-2222-2222-222222222222");
        correlation = UUID.randomUUID();
    }

    @Test
    void duplicateIdempotencyKeyIsNoOp() {
        aggregates.put(reserved());
        TimeoutCommand cmd = cmd(BattleTimeoutKind.MATCH_ACCEPTANCE, 0);
        TimeoutResult first = handler.handle(cmd);
        assertEquals(Outcome.APPLIED, first.outcome());
        TimeoutResult second = handler.handle(cmd);
        assertEquals(Outcome.DUPLICATE, second.outcome());
    }

    @Test
    void mediaTimeoutEntersRecovery() {
        aggregates.put(reserved());
        TimeoutResult result = handler.handle(cmd(BattleTimeoutKind.MEDIA_CONNECTION, 0));
        assertEquals(Outcome.APPLIED, result.outcome());
        assertEquals(BattleState.RECOVERING, result.stateAfter());
        assertFalse(result.strikeCreated());
    }

    @Test
    void readinessTimeoutAdvancesWithoutStrike() {
        BattleAggregate agg = inReadiness();
        aggregates.put(agg);
        TimeoutResult result = handler.handle(cmd(BattleTimeoutKind.READINESS, 1));
        assertEquals(Outcome.APPLIED, result.outcome());
        assertFalse(result.strikeCreated());
        assertTrue(result.detail().contains("no strike") || result.detail().contains("readiness"));
        assertEquals(2, aggregates.findById(battleId).orElseThrow().currentRound());
    }

    @Test
    void fairnessTimeoutDoesNotCreateStrike() {
        BattleAggregate agg = inFairness();
        aggregates.put(agg);
        TimeoutResult result = handler.handle(cmd(BattleTimeoutKind.FAIRNESS, 1));
        assertEquals(Outcome.APPLIED, result.outcome());
        assertFalse(result.strikeCreated());
    }

    @Test
    void scoreTimeoutDoesNotFabricateScore() {
        BattleAggregate agg = inFirstScore();
        aggregates.put(agg);
        TimeoutResult result = handler.handle(cmd(BattleTimeoutKind.SCORE, 1));
        assertEquals(Outcome.APPLIED, result.outcome());
        assertFalse(result.strikeCreated());
        // No fabricated peer score path — battle ends unresponsive
        assertEquals(BattleState.TERMINATED, result.stateAfter());
    }

    private TimeoutCommand cmd(BattleTimeoutKind kind, int round) {
        return new TimeoutCommand(
                UUID.randomUUID(),
                battleId,
                kind,
                round,
                "key-" + kind + "-" + round + "-" + battleId,
                NOW.minusSeconds(1),
                NOW);
    }

    private BattleAggregate reserved() {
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
                correlation);
    }

    private BattleAggregate activePrepared() {
        BattleAggregate agg = reserved();
        agg.connectControl(new ConnectControl(accountA, battleId, UUID.randomUUID(), 0, NOW));
        agg.connectControl(new ConnectControl(accountB, battleId, UUID.randomUUID(), 0, NOW));
        agg.connectMedia(new ConnectMedia(accountA, battleId, UUID.randomUUID(), 0, NOW));
        agg.connectMedia(new ConnectMedia(accountB, battleId, UUID.randomUUID(), 0, NOW));
        List<UUID> qs = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            qs.add(UUID.randomUUID());
        }
        agg.prepareRounds(qs, NOW, correlation);
        agg.pullEvents();
        return agg;
    }

    private BattleAggregate inFirstScore() {
        BattleAggregate agg = activePrepared();
        long seq = agg.sequence();
        UUID turn = UUID.randomUUID();
        agg.answerStarted(new AnswerStarted(accountA, battleId, UUID.randomUUID(), seq, NOW, 1, turn));
        seq = agg.sequence();
        agg.answerCompleted(new AnswerCompleted(accountA, battleId, UUID.randomUUID(), seq, NOW, 1, turn));
        agg.pullEvents();
        assertEquals(
                RoundState.FIRST_SCORE, agg.currentRoundRuntime().orElseThrow().roundState());
        return agg;
    }

    private BattleAggregate inFairness() {
        BattleAggregate agg = activePrepared();
        long seq = agg.sequence();
        UUID t1 = UUID.randomUUID();
        agg.answerStarted(new AnswerStarted(accountA, battleId, UUID.randomUUID(), seq, NOW, 1, t1));
        seq = agg.sequence();
        agg.answerCompleted(new AnswerCompleted(accountA, battleId, UUID.randomUUID(), seq, NOW, 1, t1));
        seq = agg.sequence();
        agg.submitPeerScore(new SubmitPeerScore(accountB, battleId, UUID.randomUUID(), seq, NOW, 1, accountA, 5));
        seq = agg.sequence();
        UUID t2 = UUID.randomUUID();
        agg.answerStarted(new AnswerStarted(accountB, battleId, UUID.randomUUID(), seq, NOW, 1, t2));
        seq = agg.sequence();
        agg.answerCompleted(new AnswerCompleted(accountB, battleId, UUID.randomUUID(), seq, NOW, 1, t2));
        seq = agg.sequence();
        agg.submitPeerScore(new SubmitPeerScore(accountA, battleId, UUID.randomUUID(), seq, NOW, 1, accountB, 6));
        agg.pullEvents();
        assertEquals(
                RoundState.FAIRNESS, agg.currentRoundRuntime().orElseThrow().roundState());
        return agg;
    }

    private BattleAggregate inReadiness() {
        BattleAggregate agg = inFairness();
        long seq = agg.sequence();
        agg.submitFairnessResponse(
                new SubmitFairnessResponse(accountA, battleId, UUID.randomUUID(), seq, NOW, 1, FairnessVerdict.FAIR));
        seq = agg.sequence();
        agg.submitFairnessResponse(
                new SubmitFairnessResponse(accountB, battleId, UUID.randomUUID(), seq, NOW, 1, FairnessVerdict.FAIR));
        seq = agg.sequence();
        agg.discussionReady(new DiscussionReady(accountA, battleId, UUID.randomUUID(), seq, NOW, 1));
        agg.pullEvents();
        assertEquals(
                RoundState.READINESS, agg.currentRoundRuntime().orElseThrow().roundState());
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

    private static final class InMemoryRounds implements BattleRoundRepository {
        private final Map<UUID, BattleRound> byId = new ConcurrentHashMap<>();

        @Override
        public BattleRound create(BattleRound round) {
            byId.put(round.id(), round);
            return round;
        }

        @Override
        public Optional<BattleRound> findByBattleAndRoundNumber(UUID battleId, int roundNumber) {
            return byId.values().stream()
                    .filter(r -> r.battleId().equals(battleId) && r.roundNumber() == roundNumber)
                    .findFirst();
        }

        @Override
        public List<BattleRound> findBattleRounds(UUID battleId) {
            return byId.values().stream()
                    .filter(r -> r.battleId().equals(battleId))
                    .toList();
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
}
