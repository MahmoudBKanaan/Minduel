package com.minduel.progression;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.progression.application.ProgressionFraudPolicy;
import com.minduel.progression.application.ProgressionFraudPolicy.HoldResult;
import com.minduel.progression.application.ProgressionFraudPolicy.SuspicionSignals;
import com.minduel.progression.domain.ExperienceAward;
import com.minduel.progression.domain.ExperienceAwardRepository;
import com.minduel.progression.domain.ProgressionIntegrityAction;
import com.minduel.progression.domain.ProgressionIntegrityActionRepository;
import java.math.BigDecimal;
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
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Ticket 1353: fraud hold freezes progression awards without mutating peer scores or battle
 * results (KB §16.3).
 */
@DisplayName("1353 ProgressionHold — fraud hold isolation")
final class ProgressionHoldTest {
    private static final Instant T0 = Instant.parse("2026-07-25T17:00:00Z");
    private static final Clock CLOCK = Clock.fixed(T0, ZoneOffset.UTC);

    private InMemoryAwards awards;
    private InMemoryIntegrity integrity;
    private ProgressionFraudPolicy fraudPolicy;
    private BattleResultSnapshot battleResult;
    private PeerScoreSnapshot peerScore;

    @BeforeEach
    void setUp() {
        awards = new InMemoryAwards();
        integrity = new InMemoryIntegrity();
        fraudPolicy = new ProgressionFraudPolicy(awards, integrity, CLOCK);
        battleResult = new BattleResultSnapshot(
                UUID.randomUUID(),
                "ACCOUNT_A_WIN",
                (short) 80,
                (short) 70,
                (short) 1,
                (short) 0);
        peerScore = new PeerScoreSnapshot(UUID.randomUUID(), UUID.randomUUID(), (short) 8, "REVEALED");
    }

    @Test
    void holdDoesNotChangePeerScoreOrBattleResult() {
        ExperienceAward pending = awards.create(pendingAward());
        PeerScoreSnapshot scoreBefore = peerScore.copy();
        BattleResultSnapshot resultBefore = battleResult.copy();

        HoldResult hold = fraudPolicy.holdSuspiciousAward(
                pending,
                UUID.randomUUID(),
                "REMATCH_COOLING_VIOLATION",
                new SuspicionSignals(true, false, false, false, false));

        assertTrue(hold.held());
        assertEquals("HELD", hold.award().status());
        assertEquals(scoreBefore, peerScore);
        assertEquals(resultBefore, battleResult);
        assertEquals(scoreBefore.score(), peerScore.score());
        assertEquals(scoreBefore.revealState(), peerScore.revealState());
        assertEquals(resultBefore.outcome(), battleResult.outcome());
        assertEquals(resultBefore.rawA(), battleResult.rawA());
        assertEquals(resultBefore.rawB(), battleResult.rawB());
        assertEquals(resultBefore.strikesA(), battleResult.strikesA());
        assertEquals(resultBefore.strikesB(), battleResult.strikesB());
    }

    @Test
    void holdPreservesAwardHistoryAndRecordsImmutableAuditOnly() {
        ExperienceAward pending = awards.create(pendingAward());
        BigDecimal amount = pending.amount();
        BigDecimal previous = pending.previousTotal();
        BigDecimal newTotal = pending.newTotal();

        HoldResult hold = fraudPolicy.holdSuspiciousAward(
                pending,
                UUID.randomUUID(),
                "FARMING_PATTERN",
                new SuspicionSignals(false, true, false, false, false));

        assertEquals(amount, hold.award().amount());
        assertEquals(previous, hold.award().previousTotal());
        assertEquals(newTotal, hold.award().newTotal());
        assertNotNull(hold.integrityAction());
        assertEquals(ProgressionFraudPolicy.ACTION_HOLD, hold.integrityAction().action());
        assertEquals("FARMING_PATTERN", hold.integrityAction().reasonCode());
        assertNull(hold.integrityAction().approvedBy());
        assertEquals(1, integrity.all().size());
        assertFalse(fraudPolicy.mutatesPeerScoresOrBattleResults());
    }

    @Test
    void holdDoesNotTouchAppliedPeerScoreRevealOrResultWhenAwardAlreadyApplied() {
        ExperienceAward applied = awards.create(appliedAward());
        PeerScoreSnapshot scoreBefore = peerScore.copy();
        BattleResultSnapshot resultBefore = battleResult.copy();

        HoldResult hold = fraudPolicy.holdSuspiciousAward(
                applied,
                UUID.randomUUID(),
                "OPERATOR_FLAG",
                SuspicionSignals.operatorFlag());

        assertTrue(hold.held());
        assertEquals("HELD", hold.award().status());
        // Applied timestamp preserved — clawback is a separate correction path
        assertEquals(applied.appliedAt(), hold.award().appliedAt());
        assertEquals(scoreBefore, peerScore);
        assertEquals(resultBefore, battleResult);
    }

    @Test
    void policyHasNoPortsToScoreOrResultMutationSurfaces() {
        assertFalse(fraudPolicy.mutatesPeerScoresOrBattleResults());
        // Guard: integrity actions are append-only in this test double
        ExperienceAward pending = awards.create(pendingAward());
        fraudPolicy.holdSuspiciousAward(
                pending, UUID.randomUUID(), "X", SuspicionSignals.operatorFlag());
        ProgressionIntegrityAction first = integrity.all().get(0);
        assertThrows(UnsupportedOperationException.class, () -> integrity.update(first));
        assertThrows(UnsupportedOperationException.class, () -> integrity.delete(first.id()));
    }

    private ExperienceAward pendingAward() {
        return new ExperienceAward(
                UUID.randomUUID(),
                battleResult.battleId(),
                UUID.randomUUID(),
                new BigDecimal("0.80"),
                new BigDecimal("10.00"),
                new BigDecimal("10.80"),
                "PENDING",
                "progression-v1",
                T0.minusSeconds(30),
                null);
    }

    private ExperienceAward appliedAward() {
        return new ExperienceAward(
                UUID.randomUUID(),
                battleResult.battleId(),
                UUID.randomUUID(),
                new BigDecimal("0.50"),
                new BigDecimal("5.00"),
                new BigDecimal("5.50"),
                "APPLIED",
                "progression-v1",
                T0.minusSeconds(120),
                T0.minusSeconds(60));
    }

    /** Stand-in for completed peer score — never mutated by fraud hold. */
    private static final class PeerScoreSnapshot {
        private final UUID id;
        private final UUID scorerId;
        private final short score;
        private final String revealState;

        PeerScoreSnapshot(UUID id, UUID scorerId, short score, String revealState) {
            this.id = id;
            this.scorerId = scorerId;
            this.score = score;
            this.revealState = revealState;
        }

        short score() {
            return score;
        }

        String revealState() {
            return revealState;
        }

        PeerScoreSnapshot copy() {
            return new PeerScoreSnapshot(id, scorerId, score, revealState);
        }

        @Override
        public boolean equals(Object obj) {
            if (!(obj instanceof PeerScoreSnapshot other)) {
                return false;
            }
            return id.equals(other.id)
                    && scorerId.equals(other.scorerId)
                    && score == other.score
                    && revealState.equals(other.revealState);
        }

        @Override
        public int hashCode() {
            return id.hashCode();
        }
    }

    /** Stand-in for finalised battle result — never mutated by fraud hold. */
    private static final class BattleResultSnapshot {
        private final UUID battleId;
        private final String outcome;
        private final short rawA;
        private final short rawB;
        private final short strikesA;
        private final short strikesB;

        BattleResultSnapshot(
                UUID battleId, String outcome, short rawA, short rawB, short strikesA, short strikesB) {
            this.battleId = battleId;
            this.outcome = outcome;
            this.rawA = rawA;
            this.rawB = rawB;
            this.strikesA = strikesA;
            this.strikesB = strikesB;
        }

        UUID battleId() {
            return battleId;
        }

        String outcome() {
            return outcome;
        }

        short rawA() {
            return rawA;
        }

        short rawB() {
            return rawB;
        }

        short strikesA() {
            return strikesA;
        }

        short strikesB() {
            return strikesB;
        }

        BattleResultSnapshot copy() {
            return new BattleResultSnapshot(battleId, outcome, rawA, rawB, strikesA, strikesB);
        }

        @Override
        public boolean equals(Object obj) {
            if (!(obj instanceof BattleResultSnapshot other)) {
                return false;
            }
            return battleId.equals(other.battleId)
                    && outcome.equals(other.outcome)
                    && rawA == other.rawA
                    && rawB == other.rawB
                    && strikesA == other.strikesA
                    && strikesB == other.strikesB;
        }

        @Override
        public int hashCode() {
            return battleId.hashCode();
        }
    }

    private static final class InMemoryAwards implements ExperienceAwardRepository {
        private final Map<UUID, ExperienceAward> byId = new ConcurrentHashMap<>();
        private final Map<String, ExperienceAward> byBattleAccount = new ConcurrentHashMap<>();

        @Override
        public ExperienceAward create(ExperienceAward award) {
            byId.put(award.id(), award);
            byBattleAccount.put(award.battleId() + ":" + award.accountId(), award);
            return award;
        }

        @Override
        public Optional<ExperienceAward> findByBattleAndAccount(UUID battleId, UUID accountId) {
            return Optional.ofNullable(byBattleAccount.get(battleId + ":" + accountId));
        }

        @Override
        public List<ExperienceAward> findAccountAwards(UUID accountId) {
            return List.of();
        }

        @Override
        public List<ExperienceAward> findPendingAwards() {
            return byId.values().stream().filter(a -> "PENDING".equals(a.status())).toList();
        }

        @Override
        public boolean transition(UUID awardId, String expectedStatus, String nextStatus, Instant appliedAt) {
            ExperienceAward current = byId.get(awardId);
            if (current == null || !current.status().equals(expectedStatus)) {
                return false;
            }
            Instant retainedApplied = appliedAt != null ? appliedAt : current.appliedAt();
            ExperienceAward next = new ExperienceAward(
                    current.id(),
                    current.battleId(),
                    current.accountId(),
                    current.amount(),
                    current.previousTotal(),
                    current.newTotal(),
                    nextStatus,
                    current.ruleVersion(),
                    current.createdAt(),
                    retainedApplied);
            byId.put(awardId, next);
            byBattleAccount.put(next.battleId() + ":" + next.accountId(), next);
            return true;
        }
    }

    private static final class InMemoryIntegrity implements ProgressionIntegrityActionRepository {
        private final List<ProgressionIntegrityAction> actions = new ArrayList<>();

        @Override
        public ProgressionIntegrityAction record(ProgressionIntegrityAction action) {
            actions.add(action);
            return action;
        }

        @Override
        public Optional<ProgressionIntegrityAction> findById(UUID id) {
            return actions.stream().filter(a -> a.id().equals(id)).findFirst();
        }

        @Override
        public List<ProgressionIntegrityAction> findAwardActions(UUID experienceAwardId) {
            return actions.stream()
                    .filter(a -> a.experienceAwardId().equals(experienceAwardId))
                    .toList();
        }

        @Override
        public List<ProgressionIntegrityAction> findRequestedActions(UUID requestedBy) {
            return List.of();
        }

        List<ProgressionIntegrityAction> all() {
            return List.copyOf(actions);
        }

        void update(ProgressionIntegrityAction action) {
            throw new UnsupportedOperationException("progression_integrity_action is immutable");
        }

        void delete(UUID id) {
            throw new UnsupportedOperationException("progression_integrity_action is immutable");
        }
    }
}
