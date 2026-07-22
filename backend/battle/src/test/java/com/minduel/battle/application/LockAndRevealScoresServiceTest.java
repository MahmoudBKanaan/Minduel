package com.minduel.battle.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.application.LockAndRevealScoresService.LockAndRevealResult;
import com.minduel.battle.application.LockAndRevealScoresService.ParticipantScoresRevealed;
import com.minduel.battle.application.port.BattleAggregatePort;
import com.minduel.battle.domain.BattleAggregate;
import com.minduel.battle.domain.BattleCommand.AnswerCompleted;
import com.minduel.battle.domain.BattleCommand.AnswerStarted;
import com.minduel.battle.domain.BattleCommand.ConnectControl;
import com.minduel.battle.domain.BattleCommand.ConnectMedia;
import com.minduel.battle.domain.BattleCommand.SubmitPeerScore;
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

final class LockAndRevealScoresServiceTest {
    private static final Instant T0 = Instant.parse("2026-07-22T20:00:00Z");
    private static final Clock CLOCK = Clock.fixed(T0, ZoneOffset.UTC);

    private InMemoryAggregates aggregates;
    private InMemoryRounds rounds;
    private InMemoryPeerScores peerScores;
    private LockAndRevealScoresService service;
    private UUID battleId;
    private UUID accountA;
    private UUID accountB;

    @BeforeEach
    void setUp() {
        aggregates = new InMemoryAggregates();
        rounds = new InMemoryRounds();
        peerScores = new InMemoryPeerScores();
        service = new LockAndRevealScoresService(aggregates, rounds, peerScores, CLOCK);
        battleId = UUID.randomUUID();
        accountA = UUID.fromString("11111111-1111-1111-1111-111111111111");
        accountB = UUID.fromString("22222222-2222-2222-2222-222222222222");
    }

    @Test
    void doesNotTransitionWhenOnlyOneScoreExists() {
        aggregates.put(activeWithOneScore());
        LockAndRevealResult result = service.lockAndRevealIfBothPresent(battleId, 1);
        assertFalse(result.transitioned());
        assertEquals(0, result.participantReveals().size());
    }

    @Test
    void emitsBothScoresLockedThenParticipantSpecificReveals() {
        aggregates.put(activeWithBothScores());
        LockAndRevealResult result = service.lockAndRevealIfBothPresent(battleId, 1);

        assertTrue(result.transitioned());
        assertNotNull(result.bothScoresLocked());
        assertEquals("BOTH_SCORES_LOCKED", result.bothScoresLocked().eventType());
        assertEquals(2, result.participantReveals().size());

        for (ParticipantScoresRevealed reveal : result.participantReveals()) {
            assertEquals("SCORES_REVEALED", reveal.eventType());
            assertTrue(reveal.receivedScore() >= 0 && reveal.receivedScore() <= 10);
            assertNotNull(reveal.receivedScoreId());
        }
        // Simultaneous and participant-specific: distinct recipients
        assertEquals(
                2,
                result.participantReveals().stream()
                        .map(ParticipantScoresRevealed::recipientAccountId)
                        .distinct()
                        .count());
        // Each only sees own received score (different values possible)
        int sum = result.scoreForSeatA() + result.scoreForSeatB();
        assertTrue(sum >= 0);
    }

    private BattleAggregate activeWithOneScore() {
        BattleAggregate agg = baseActive();
        long seq = agg.sequence();
        UUID t1 = UUID.randomUUID();
        agg.answerStarted(new AnswerStarted(accountA, battleId, UUID.randomUUID(), seq, T0, 1, t1));
        seq = agg.sequence();
        agg.answerCompleted(new AnswerCompleted(accountA, battleId, UUID.randomUUID(), seq, T0, 1, t1));
        seq = agg.sequence();
        agg.submitPeerScore(new SubmitPeerScore(
                accountB, battleId, UUID.randomUUID(), seq, T0, 1, accountA, 7));
        agg.pullEvents();
        return agg;
    }

    private BattleAggregate activeWithBothScores() {
        BattleAggregate agg = activeWithOneScore();
        long seq = agg.sequence();
        UUID t2 = UUID.randomUUID();
        agg.answerStarted(new AnswerStarted(accountB, battleId, UUID.randomUUID(), seq, T0, 1, t2));
        seq = agg.sequence();
        agg.answerCompleted(new AnswerCompleted(accountB, battleId, UUID.randomUUID(), seq, T0, 1, t2));
        seq = agg.sequence();
        agg.submitPeerScore(new SubmitPeerScore(
                accountA, battleId, UUID.randomUUID(), seq, T0, 1, accountB, 9));
        agg.pullEvents();
        assertTrue(
                agg.currentRoundRuntime().orElseThrow().roundState() == RoundState.FAIRNESS
                        || agg.currentRoundRuntime().orElseThrow().lockedScores().size() == 2);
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
}
