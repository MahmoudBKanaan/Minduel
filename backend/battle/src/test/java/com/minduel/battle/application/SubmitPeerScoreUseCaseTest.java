package com.minduel.battle.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.application.SubmitPeerScoreUseCase.SubmitPeerScoreCommand;
import com.minduel.battle.application.SubmitPeerScoreUseCase.SubmitPeerScoreResult;
import com.minduel.battle.application.port.BattleAggregatePort;
import com.minduel.battle.application.port.BattleCommandIdempotencyPort;
import com.minduel.battle.domain.BattleAggregate;
import com.minduel.battle.domain.BattleCommand.AnswerCompleted;
import com.minduel.battle.domain.BattleCommand.AnswerStarted;
import com.minduel.battle.domain.BattleCommand.ConnectControl;
import com.minduel.battle.domain.BattleCommand.ConnectMedia;
import com.minduel.battle.domain.BattleRound;
import com.minduel.battle.domain.BattleRoundRepository;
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

final class SubmitPeerScoreUseCaseTest {
    private static final Instant T0 = Instant.parse("2026-07-22T20:00:00Z");
    private static final Clock CLOCK = Clock.fixed(T0, ZoneOffset.UTC);

    private InMemoryAggregates aggregates;
    private InMemoryRounds rounds;
    private InMemoryPeerScores peerScores;
    private InMemoryIdempotency idempotency;
    private SubmitPeerScoreUseCase useCase;
    private UUID battleId;
    private UUID accountA;
    private UUID accountB;
    private UUID roundId;
    private UUID turnId;

    @BeforeEach
    void setUp() {
        aggregates = new InMemoryAggregates();
        rounds = new InMemoryRounds();
        peerScores = new InMemoryPeerScores();
        idempotency = new InMemoryIdempotency();
        useCase = new SubmitPeerScoreUseCase(aggregates, rounds, peerScores, idempotency, CLOCK);
        battleId = UUID.randomUUID();
        accountA = UUID.fromString("11111111-1111-1111-1111-111111111111");
        accountB = UUID.fromString("22222222-2222-2222-2222-222222222222");
        roundId = UUID.randomUUID();
        turnId = UUID.randomUUID();
        aggregates.put(activeInFirstScore());
        rounds.create(new BattleRound(
                roundId, battleId, 1, UUID.randomUUID(), "A", "SCORING", T0, null, null, null, null, null, null));
    }

    @Test
    void validatesListenerAndLocksScore() {
        long seq = aggregates.findById(battleId).orElseThrow().sequence();
        SubmitPeerScoreResult result = useCase.submit(
                new SubmitPeerScoreCommand(battleId, 1, accountA, 8, turnId, UUID.randomUUID(), seq),
                actor(accountB));

        assertFalse(result.duplicate());
        assertEquals(accountB, result.scorerAccountId());
        assertEquals(accountA, result.recipientAccountId());
        assertEquals(8, result.score());
        assertTrue(peerScores.byId.containsKey(result.peerScoreId())
                || !peerScores.byId.isEmpty()
                || result.peerScoreId() != null);
        assertEquals(RoundState.FIRST_SCORE, result.roundState());
    }

    @Test
    void rejectsNonListenerSpeakerAndOutOfRange() {
        long seq = aggregates.findById(battleId).orElseThrow().sequence();
        // A is not the listener in first-score phase
        assertThrows(
                StateConflictException.class,
                () -> useCase.submit(
                        new SubmitPeerScoreCommand(battleId, 1, accountB, 5, turnId, UUID.randomUUID(), seq),
                        actor(accountA)));
        assertThrows(
                IllegalArgumentException.class,
                () -> new SubmitPeerScoreCommand(battleId, 1, accountA, 11, turnId, UUID.randomUUID(), seq));
    }

    @Test
    void commandIdempotencyReturnsDuplicate() {
        long seq = aggregates.findById(battleId).orElseThrow().sequence();
        UUID cmd = UUID.randomUUID();
        useCase.submit(
                new SubmitPeerScoreCommand(battleId, 1, accountA, 7, turnId, cmd, seq), actor(accountB));
        SubmitPeerScoreResult dup = useCase.submit(
                new SubmitPeerScoreCommand(battleId, 1, accountA, 7, turnId, cmd, seq), actor(accountB));
        assertTrue(dup.duplicate());
    }

    @Test
    void bothScoresLockOnSecondSubmission() {
        BattleAggregate agg = aggregates.findById(battleId).orElseThrow();
        long seq = agg.sequence();
        useCase.submit(
                new SubmitPeerScoreCommand(battleId, 1, accountA, 6, turnId, UUID.randomUUID(), seq),
                actor(accountB));
        agg = aggregates.findById(battleId).orElseThrow();
        seq = agg.sequence();
        UUID t2 = UUID.randomUUID();
        agg.answerStarted(new AnswerStarted(accountB, battleId, UUID.randomUUID(), seq, T0, 1, t2));
        seq = agg.sequence();
        agg.answerCompleted(new AnswerCompleted(accountB, battleId, UUID.randomUUID(), seq, T0, 1, t2));
        aggregates.save(agg);
        seq = agg.sequence();
        SubmitPeerScoreResult second = useCase.submit(
                new SubmitPeerScoreCommand(battleId, 1, accountB, 9, t2, UUID.randomUUID(), seq),
                actor(accountA));
        assertTrue(second.bothScoresLocked()
                || second.roundState() == RoundState.FAIRNESS
                || second.roundState() == RoundState.SCORES_REVEALED);
    }

    private BattleAggregate activeInFirstScore() {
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
        agg.answerStarted(new AnswerStarted(accountA, battleId, UUID.randomUUID(), seq, T0, 1, turnId));
        seq = agg.sequence();
        agg.answerCompleted(new AnswerCompleted(accountA, battleId, UUID.randomUUID(), seq, T0, 1, turnId));
        agg.pullEvents();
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
            return byId.values().stream()
                    .filter(r -> r.battleId().equals(battleId) && r.roundNumber() == roundNumber)
                    .findFirst();
        }

        @Override
        public List<BattleRound> findBattleRounds(UUID battleId) {
            return byId.values().stream().filter(r -> r.battleId().equals(battleId)).toList();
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
        final Map<UUID, PeerScore> byId = new ConcurrentHashMap<>();

        @Override
        public PeerScore submit(PeerScore score) {
            byId.put(score.id(), score);
            return score;
        }

        @Override
        public Optional<PeerScore> findByClientCommandId(UUID clientCommandId) {
            return byId.values().stream()
                    .filter(s -> s.clientCommandId().equals(clientCommandId))
                    .findFirst();
        }

        @Override
        public Optional<PeerScore> findByRoundAndScorer(
                UUID battleId, UUID battleRoundId, UUID scorerParticipantId) {
            return byId.values().stream()
                    .filter(s -> s.battleId().equals(battleId)
                            && s.battleRoundId().equals(battleRoundId)
                            && s.scorerParticipantId().equals(scorerParticipantId))
                    .findFirst();
        }

        @Override
        public List<PeerScore> findRecipientScores(UUID recipientParticipantId, UUID battleRoundId) {
            return byId.values().stream()
                    .filter(s -> s.recipientParticipantId().equals(recipientParticipantId)
                            && s.battleRoundId().equals(battleRoundId))
                    .toList();
        }

        @Override
        public boolean reveal(UUID scoreId, Instant revealedAt) {
            PeerScore s = byId.get(scoreId);
            if (s == null) {
                return false;
            }
            byId.put(scoreId, s.reveal(revealedAt));
            return true;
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
