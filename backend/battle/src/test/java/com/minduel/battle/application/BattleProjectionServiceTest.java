package com.minduel.battle.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.application.BattleProjectionService.DualSeatProjections;
import com.minduel.battle.application.BattleProjectionService.RevealState;
import com.minduel.battle.application.BattleProjectionService.SeatProjection;
import com.minduel.battle.application.port.BattleAggregatePort;
import com.minduel.battle.domain.BattleAggregate;
import com.minduel.battle.domain.BattleCommand.AnswerCompleted;
import com.minduel.battle.domain.BattleCommand.AnswerStarted;
import com.minduel.battle.domain.BattleCommand.ConnectControl;
import com.minduel.battle.domain.BattleCommand.ConnectMedia;
import com.minduel.battle.domain.BattleCommand.SubmitPeerScore;
import com.minduel.battle.domain.ParticipantSeat;
import com.minduel.battle.domain.RoundState;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

final class BattleProjectionServiceTest {
    private static final Instant T0 = Instant.parse("2026-07-22T10:00:00Z");

    private InMemoryAggregates aggregates;
    private BattleProjectionService service;
    private UUID battleId;
    private UUID accountA;
    private UUID accountB;
    private UUID correlation;

    @BeforeEach
    void setUp() {
        aggregates = new InMemoryAggregates();
        service = new BattleProjectionService(aggregates);
        battleId = UUID.randomUUID();
        accountA = UUID.fromString("11111111-1111-1111-1111-111111111111");
        accountB = UUID.fromString("22222222-2222-2222-2222-222222222222");
        correlation = UUID.randomUUID();
    }

    @Test
    void producesSeparateSeatAAndSeatBProjections() {
        aggregates.put(activeRound());
        DualSeatProjections dual = service.projectBothSeats(battleId);

        assertEquals(ParticipantSeat.A, dual.seatA().recipientSeat());
        assertEquals(ParticipantSeat.B, dual.seatB().recipientSeat());
        assertEquals(accountA, dual.seatA().self().accountId());
        assertEquals(accountB, dual.seatB().self().accountId());
        assertEquals(accountB, dual.seatA().opponent().accountId());
        assertEquals(accountA, dual.seatB().opponent().accountId());
        assertEquals("Alpha", dual.seatA().self().publicAlias());
        assertEquals("Bravo", dual.seatA().opponent().publicAlias());
        assertNotEquals(dual.seatA().self().accountId(), dual.seatA().opponent().accountId());
    }

    @Test
    void omitsLiveStrikeTotalsOpponentPrivateFieldsAndUnreceivedScores() {
        BattleAggregate agg = activeRound();
        walkToFirstScoreOnly(agg);
        aggregates.put(agg);

        SeatProjection forA = service.projectForSeat(agg, ParticipantSeat.A);
        SeatProjection forB = service.projectForSeat(agg, ParticipantSeat.B);

        // A has not submitted a score (A is speaker; B scores A). B may have submitted.
        assertNull(forA.scores().receivedScore());
        assertNull(forB.scores().receivedScore()); // concealed until reveal

        BattleProjectionService.assertNoSensitiveFields(forA.publicFields());
        BattleProjectionService.assertNoSensitiveFields(forB.publicFields());
        for (String key : BattleProjectionService.OMITTED_SENSITIVE_FIELDS) {
            assertFalse(forA.publicFields().containsKey(key));
            assertFalse(forB.publicFields().containsKey(key));
        }
        // Opponent view is public alias/avatar only — no private identity bag
        assertNotNull(forA.opponent().publicAlias());
        assertNotNull(forA.opponent().avatarId());
    }

    @Test
    void revealsReceivedScoreOnlyAfterBothScoresLocked() {
        BattleAggregate agg = activeRound();
        walkFullRoundToFairness(agg);
        aggregates.put(agg);

        SeatProjection forA = service.projectForAccount(battleId, accountA);
        assertEquals(RevealState.REVEALED, forA.scores().revealState());
        assertNotNull(forA.scores().receivedScore());
        // A received score from B (score for speaker A)
        assertEquals(8, forA.scores().receivedScore());
    }

    @Test
    void ownSubmittedVisibleToScorerBeforeRevealButNotReceived() {
        BattleAggregate agg = activeRound();
        // A answers; B scores A with 7
        long seq = agg.sequence();
        UUID turn = UUID.randomUUID();
        agg.answerStarted(new AnswerStarted(accountA, battleId, UUID.randomUUID(), seq, T0, 1, turn));
        seq = agg.sequence();
        agg.answerCompleted(new AnswerCompleted(accountA, battleId, UUID.randomUUID(), seq, T0, 1, turn));
        seq = agg.sequence();
        agg.submitPeerScore(new SubmitPeerScore(
                accountB, battleId, UUID.randomUUID(), seq, T0, 1, accountA, 7));
        aggregates.put(agg);

        SeatProjection forB = service.projectForSeat(agg, ParticipantSeat.B);
        assertEquals(RevealState.OWN_SUBMITTED, forB.scores().revealState());
        assertEquals(7, forB.scores().ownSubmittedScore());
        assertNull(forB.scores().receivedScore());

        SeatProjection forA = service.projectForSeat(agg, ParticipantSeat.A);
        assertNull(forA.scores().receivedScore());
        assertEquals(RevealState.NOT_SUBMITTED, forA.scores().revealState());
    }

    @Test
    void rejectsNonParticipant() {
        aggregates.put(activeRound());
        assertThrows(
                ObjectForbiddenException.class,
                () -> service.projectForAccount(battleId, UUID.randomUUID()));
    }

    private BattleAggregate activeRound() {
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
                correlation);
        agg.connectControl(new ConnectControl(accountA, battleId, UUID.randomUUID(), 0, T0));
        agg.connectControl(new ConnectControl(accountB, battleId, UUID.randomUUID(), 0, T0));
        agg.connectMedia(new ConnectMedia(accountA, battleId, UUID.randomUUID(), 0, T0));
        agg.connectMedia(new ConnectMedia(accountB, battleId, UUID.randomUUID(), 0, T0));
        List<UUID> qs = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            qs.add(UUID.randomUUID());
        }
        agg.prepareRounds(qs, T0, correlation);
        agg.pullEvents();
        return agg;
    }

    private void walkToFirstScoreOnly(BattleAggregate agg) {
        long seq = agg.sequence();
        UUID turn = UUID.randomUUID();
        agg.answerStarted(new AnswerStarted(accountA, battleId, UUID.randomUUID(), seq, T0, 1, turn));
        seq = agg.sequence();
        agg.answerCompleted(new AnswerCompleted(accountA, battleId, UUID.randomUUID(), seq, T0, 1, turn));
        assertEquals(RoundState.FIRST_SCORE, agg.currentRoundRuntime().orElseThrow().roundState());
    }

    private void walkFullRoundToFairness(BattleAggregate agg) {
        long seq = agg.sequence();
        UUID t1 = UUID.randomUUID();
        agg.answerStarted(new AnswerStarted(accountA, battleId, UUID.randomUUID(), seq, T0, 1, t1));
        seq = agg.sequence();
        agg.answerCompleted(new AnswerCompleted(accountA, battleId, UUID.randomUUID(), seq, T0, 1, t1));
        seq = agg.sequence();
        agg.submitPeerScore(new SubmitPeerScore(
                accountB, battleId, UUID.randomUUID(), seq, T0, 1, accountA, 8));
        seq = agg.sequence();
        UUID t2 = UUID.randomUUID();
        agg.answerStarted(new AnswerStarted(accountB, battleId, UUID.randomUUID(), seq, T0, 1, t2));
        seq = agg.sequence();
        agg.answerCompleted(new AnswerCompleted(accountB, battleId, UUID.randomUUID(), seq, T0, 1, t2));
        seq = agg.sequence();
        agg.submitPeerScore(new SubmitPeerScore(
                accountA, battleId, UUID.randomUUID(), seq, T0, 1, accountB, 9));
        assertEquals(RoundState.FAIRNESS, agg.currentRoundRuntime().orElseThrow().roundState());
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
}
