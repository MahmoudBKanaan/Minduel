package com.minduel.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.application.BattleProjectionService;
import com.minduel.battle.application.BattleProjectionService.DualSeatProjections;
import com.minduel.battle.application.BattleProjectionService.RevealState;
import com.minduel.battle.application.BattleProjectionService.SeatProjection;
import com.minduel.battle.application.ObjectForbiddenException;
import com.minduel.battle.application.port.BattleAggregatePort;
import com.minduel.battle.domain.BattleAggregate;
import com.minduel.battle.domain.BattleCommand.AnswerCompleted;
import com.minduel.battle.domain.BattleCommand.AnswerStarted;
import com.minduel.battle.domain.BattleCommand.ConnectControl;
import com.minduel.battle.domain.BattleCommand.ConnectMedia;
import com.minduel.battle.domain.BattleCommand.SubmitPeerScore;
import com.minduel.battle.domain.ParticipantSeat;
import com.minduel.battle.domain.RoundState;
import java.lang.reflect.RecordComponent;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Projection privacy (ticket 1280): recipient-specific state and absence of prohibited fields
 * (strikes, private identity, unreceived scores).
 */
final class BattleProjectionPrivacyTest {
    private static final Instant T0 = Instant.parse("2026-07-22T17:30:00Z");

    private InMemoryAggregates aggregates;
    private BattleProjectionService projections;
    private UUID battleId;
    private UUID accountA;
    private UUID accountB;

    @BeforeEach
    void setUp() {
        aggregates = new InMemoryAggregates();
        projections = new BattleProjectionService(aggregates);
        battleId = UUID.randomUUID();
        accountA = UUID.fromString("11111111-1111-1111-1111-111111111111");
        accountB = UUID.fromString("22222222-2222-2222-2222-222222222222");
    }

    @Test
    void recipientSpecificStateDiffersBySeat() {
        BattleAggregate agg = activeWithOneScoreLocked();
        aggregates.put(agg);

        SeatProjection forA = projections.projectForAccount(battleId, accountA);
        SeatProjection forB = projections.projectForAccount(battleId, accountB);

        assertEquals(ParticipantSeat.A, forA.recipientSeat());
        assertEquals(ParticipantSeat.B, forB.recipientSeat());
        assertEquals(accountA, forA.self().accountId());
        assertEquals(accountB, forB.self().accountId());
        assertEquals(accountB, forA.opponent().accountId());
        assertEquals(accountA, forB.opponent().accountId());

        // Scorer B sees own submitted; speaker A does not see received yet
        assertEquals(RevealState.OWN_SUBMITTED, forB.scores().revealState());
        assertEquals(7, forB.scores().ownSubmittedScore());
        assertNull(forB.scores().receivedScore());
        assertEquals(RevealState.NOT_SUBMITTED, forA.scores().revealState());
        assertNull(forA.scores().ownSubmittedScore());
        assertNull(forA.scores().receivedScore());

        DualSeatProjections dual = projections.projectBothSeats(battleId);
        assertNotEquals(dual.seatA().self().accountId(), dual.seatB().self().accountId());
        assertEquals(dual.seatA().self().accountId(), dual.seatB().opponent().accountId());
    }

    @Test
    void prohibitedFieldsAbsentFromPublicProjectionMaps() {
        BattleAggregate agg = activeWithOneScoreLocked();
        aggregates.put(agg);
        DualSeatProjections dual = projections.projectBothSeats(battleId);

        for (SeatProjection seat : List.of(dual.seatA(), dual.seatB())) {
            BattleProjectionService.assertNoSensitiveFields(seat.publicFields());
            for (String prohibited : BattleProjectionService.OMITTED_SENSITIVE_FIELDS) {
                assertFalse(
                        seat.publicFields().containsKey(prohibited),
                        "publicFields must not contain " + prohibited);
                assertFalse(
                        containsProhibitedKeyIgnoreCase(seat.publicFields(), prohibited),
                        "publicFields must not contain case-variant of " + prohibited);
            }
            assertNoProhibitedNamesInRecordTree(seat);
        }
    }

    @Test
    void unreceivedScoresRemainNullUntilReveal() {
        BattleAggregate agg = activeWithOneScoreLocked();
        aggregates.put(agg);
        SeatProjection forA = projections.projectForSeat(agg, ParticipantSeat.A);
        SeatProjection forB = projections.projectForSeat(agg, ParticipantSeat.B);
        assertNull(forA.scores().receivedScore());
        assertNull(forB.scores().receivedScore());

        // Complete reveal path
        long seq = agg.sequence();
        UUID t2 = UUID.randomUUID();
        agg.answerStarted(new AnswerStarted(accountB, battleId, UUID.randomUUID(), seq, T0, 1, t2));
        seq = agg.sequence();
        agg.answerCompleted(new AnswerCompleted(accountB, battleId, UUID.randomUUID(), seq, T0, 1, t2));
        seq = agg.sequence();
        agg.submitPeerScore(new SubmitPeerScore(
                accountA, battleId, UUID.randomUUID(), seq, T0, 1, accountB, 9));
        aggregates.save(agg);

        SeatProjection revealedA = projections.projectForSeat(agg, ParticipantSeat.A);
        SeatProjection revealedB = projections.projectForSeat(agg, ParticipantSeat.B);
        assertEquals(RevealState.REVEALED, revealedA.scores().revealState());
        assertEquals(RevealState.REVEALED, revealedB.scores().revealState());
        assertNotNull(revealedA.scores().receivedScore());
        assertNotNull(revealedB.scores().receivedScore());
        // Still no strike / private fields
        BattleProjectionService.assertNoSensitiveFields(revealedA.publicFields());
        BattleProjectionService.assertNoSensitiveFields(revealedB.publicFields());
    }

    @Test
    void nonParticipantCannotObtainProjection() {
        aggregates.put(activeWithOneScoreLocked());
        assertThrows(
                ObjectForbiddenException.class,
                () -> projections.projectForAccount(battleId, UUID.randomUUID()));
    }

    @Test
    void opponentViewExposesOnlySafePublicIdentity() {
        aggregates.put(activeWithOneScoreLocked());
        SeatProjection forA = projections.projectForAccount(battleId, accountA);
        assertNotNull(forA.opponent().publicAlias());
        assertNotNull(forA.opponent().avatarId());
        assertEquals(ParticipantSeat.B, forA.opponent().seat());
        // Opponent is not the same as self
        assertNotEquals(forA.self().accountId(), forA.opponent().accountId());
    }

    private BattleAggregate activeWithOneScoreLocked() {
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
        UUID turn = UUID.randomUUID();
        agg.answerStarted(new AnswerStarted(accountA, battleId, UUID.randomUUID(), seq, T0, 1, turn));
        seq = agg.sequence();
        agg.answerCompleted(new AnswerCompleted(accountA, battleId, UUID.randomUUID(), seq, T0, 1, turn));
        seq = agg.sequence();
        agg.submitPeerScore(new SubmitPeerScore(
                accountB, battleId, UUID.randomUUID(), seq, T0, 1, accountA, 7));
        agg.pullEvents();
        assertEquals(RoundState.FIRST_SCORE, agg.currentRoundRuntime().orElseThrow().roundState());
        return agg;
    }

    private static boolean containsProhibitedKeyIgnoreCase(Map<String, Object> map, String prohibited) {
        String norm = normalize(prohibited);
        for (String key : map.keySet()) {
            if (normalize(key).equals(norm) || normalize(key).contains(norm)) {
                // only exact sensitive names / clear embeds
                if (normalize(key).equals(norm)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static String normalize(String s) {
        return s.toLowerCase(Locale.ROOT).replace("_", "").replace("-", "");
    }

    private static void assertNoProhibitedNamesInRecordTree(Object node) {
        if (node == null) {
            return;
        }
        if (node instanceof Map<?, ?> map) {
            for (Object key : map.keySet()) {
                String k = String.valueOf(key);
                for (String prohibited : BattleProjectionService.OMITTED_SENSITIVE_FIELDS) {
                    assertFalse(
                            normalize(k).equals(normalize(prohibited)),
                            "map key leaked: " + k);
                }
                assertNoProhibitedNamesInRecordTree(map.get(key));
            }
            return;
        }
        if (node instanceof Record record) {
            for (RecordComponent c : record.getClass().getRecordComponents()) {
                for (String prohibited : BattleProjectionService.OMITTED_SENSITIVE_FIELDS) {
                    assertFalse(
                            normalize(c.getName()).equals(normalize(prohibited)),
                            "record component leaked: " + c.getName());
                }
                try {
                    Object value = c.getAccessor().invoke(record);
                    assertNoProhibitedNamesInRecordTree(value);
                } catch (ReflectiveOperationException ex) {
                    throw new AssertionError(ex);
                }
            }
        }
    }

    private static final class InMemoryAggregates implements BattleAggregatePort {
        private final Map<UUID, BattleAggregate> byId = new ConcurrentHashMap<>();

        @Override
        public Optional<BattleAggregate> findById(UUID battleId) {
            return Optional.ofNullable(byId.get(battleId));
        }

        @Override
        public void save(BattleAggregate aggregate) {
            byId.put(aggregate.battleId(), aggregate);
        }

        void put(BattleAggregate a) {
            byId.put(a.battleId(), a);
        }
    }
}
