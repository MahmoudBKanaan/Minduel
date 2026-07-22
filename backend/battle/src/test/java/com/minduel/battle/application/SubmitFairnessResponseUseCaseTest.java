package com.minduel.battle.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.application.SubmitFairnessResponseUseCase.SubmitFairnessCommand;
import com.minduel.battle.application.SubmitFairnessResponseUseCase.SubmitFairnessResult;
import com.minduel.battle.application.port.BattleAggregatePort;
import com.minduel.battle.application.port.BattleCommandIdempotencyPort;
import com.minduel.battle.domain.BattleAggregate;
import com.minduel.battle.domain.BattleCommand.AnswerCompleted;
import com.minduel.battle.domain.BattleCommand.AnswerStarted;
import com.minduel.battle.domain.BattleCommand.ConnectControl;
import com.minduel.battle.domain.BattleCommand.ConnectMedia;
import com.minduel.battle.domain.BattleCommand.FairnessVerdict;
import com.minduel.battle.domain.BattleCommand.SubmitPeerScore;
import com.minduel.battle.domain.BattleRound;
import com.minduel.battle.domain.BattleRoundRepository;
import com.minduel.battle.domain.FairnessResponse;
import com.minduel.battle.domain.FairnessResponseRepository;
import com.minduel.battle.domain.PeerScore;
import com.minduel.battle.domain.PeerScoreRepository;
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

final class SubmitFairnessResponseUseCaseTest {
    private static final Instant T0 = Instant.parse("2026-07-22T20:00:00Z");
    private static final Clock CLOCK = Clock.fixed(T0, ZoneOffset.UTC);

    private InMemoryAggregates aggregates;
    private InMemoryRounds rounds;
    private InMemoryPeerScores peerScores;
    private InMemoryFairness fairness;
    private InMemoryIdempotency idempotency;
    private SubmitFairnessResponseUseCase useCase;
    private UUID battleId;
    private UUID accountA;
    private UUID accountB;

    @BeforeEach
    void setUp() {
        aggregates = new InMemoryAggregates();
        rounds = new InMemoryRounds();
        peerScores = new InMemoryPeerScores();
        fairness = new InMemoryFairness();
        idempotency = new InMemoryIdempotency();
        useCase = new SubmitFairnessResponseUseCase(
                aggregates, rounds, peerScores, fairness, idempotency, CLOCK);
        battleId = UUID.randomUUID();
        accountA = UUID.fromString("11111111-1111-1111-1111-111111111111");
        accountB = UUID.fromString("22222222-2222-2222-2222-222222222222");
        aggregates.put(activeInFairness());
    }

    @Test
    void fairCreatesNoStrike() {
        long seq = aggregates.findById(battleId).orElseThrow().sequence();
        SubmitFairnessResult result = useCase.submit(
                new SubmitFairnessCommand(battleId, 1, FairnessVerdict.FAIR, UUID.randomUUID(), seq),
                actor(accountA));
        assertFalse(result.strikeCreated());
        assertEquals(FairnessVerdict.FAIR, result.verdict());
        assertTrue(useCase.concealedStrikes(battleId).isEmpty());
    }

    @Test
    void unfairCreatesExactlyOneConcealedStrikeAgainstScorer() {
        long seq = aggregates.findById(battleId).orElseThrow().sequence();
        SubmitFairnessResult result = useCase.submit(
                new SubmitFairnessCommand(battleId, 1, FairnessVerdict.UNFAIR, UUID.randomUUID(), seq),
                actor(accountA));
        assertTrue(result.strikeCreated());
        assertNotNull(result.strikeAgainstScorerAccountId());
        assertEquals(accountB, result.strikeAgainstScorerAccountId());
        assertEquals(1, useCase.concealedStrikes(battleId).size());
        assertTrue(useCase.concealedStrikes(battleId).get(0).concealedDuringLiveBattle());
        assertFalse(useCase.concealedStrikes(battleId).get(0).isActiveBattleProjection());
    }

    @Test
    void duplicateFinalRejectedAndIdempotentReplay() {
        long seq = aggregates.findById(battleId).orElseThrow().sequence();
        UUID cmd = UUID.randomUUID();
        useCase.submit(
                new SubmitFairnessCommand(battleId, 1, FairnessVerdict.FAIR, cmd, seq), actor(accountA));
        SubmitFairnessResult dup = useCase.submit(
                new SubmitFairnessCommand(battleId, 1, FairnessVerdict.FAIR, cmd, seq), actor(accountA));
        assertTrue(dup.duplicate());

        // Different command id after already responded → conflict
        BattleAggregate agg = aggregates.findById(battleId).orElseThrow();
        assertThrows(
                StateConflictException.class,
                () -> useCase.submit(
                        new SubmitFairnessCommand(
                                battleId, 1, FairnessVerdict.UNFAIR, UUID.randomUUID(), agg.sequence()),
                        actor(accountA)));
    }

    @Test
    void onlyAfterReveal() {
        BattleAggregate early = baseActive();
        aggregates.put(early);
        assertThrows(
                StateConflictException.class,
                () -> useCase.submit(
                        new SubmitFairnessCommand(
                                battleId, 1, FairnessVerdict.FAIR, UUID.randomUUID(), early.sequence()),
                        actor(accountA)));
    }

    private BattleAggregate activeInFairness() {
        BattleAggregate agg = baseActive();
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
        agg.pullEvents();
        assertEquals(RoundState.FAIRNESS, agg.currentRoundRuntime().orElseThrow().roundState());
        return agg;
    }

    private BattleAggregate baseActive() {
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
        return agg;
    }

    private static ActorContext actor(UUID id) {
        return new ActorContext(UUID.randomUUID(), Optional.of(id), "127.0.0.1");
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
        @Override
        public BattleRound create(BattleRound round) {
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

    private static final class InMemoryPeerScores implements PeerScoreRepository {
        @Override
        public PeerScore submit(PeerScore score) {
            return score;
        }

        @Override
        public Optional<PeerScore> findByClientCommandId(UUID clientCommandId) {
            return Optional.empty();
        }

        @Override
        public Optional<PeerScore> findByRoundAndScorer(
                UUID battleId, UUID battleRoundId, UUID scorerParticipantId) {
            return Optional.empty();
        }

        @Override
        public List<PeerScore> findRecipientScores(UUID recipientParticipantId, UUID battleRoundId) {
            return List.of();
        }

        @Override
        public boolean reveal(UUID scoreId, Instant revealedAt) {
            return false;
        }
    }

    private static final class InMemoryFairness implements FairnessResponseRepository {
        private final Map<UUID, FairnessResponse> byPeer = new ConcurrentHashMap<>();
        private final Map<UUID, FairnessResponse> byCmd = new ConcurrentHashMap<>();

        @Override
        public FairnessResponse record(FairnessResponse response) {
            byPeer.put(response.peerScoreId(), response);
            byCmd.put(response.clientCommandId(), response);
            return response;
        }

        @Override
        public Optional<FairnessResponse> findByPeerScoreId(UUID peerScoreId) {
            return Optional.ofNullable(byPeer.get(peerScoreId));
        }

        @Override
        public Optional<FairnessResponse> findByClientCommandId(UUID clientCommandId) {
            return Optional.ofNullable(byCmd.get(clientCommandId));
        }

        @Override
        public List<FairnessResponse> findParticipantResponses(UUID recipientParticipantId) {
            return byPeer.values().stream()
                    .filter(r -> r.recipientParticipantId().equals(recipientParticipantId))
                    .toList();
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
}
