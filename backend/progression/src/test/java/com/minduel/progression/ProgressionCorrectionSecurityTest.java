package com.minduel.progression;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.progression.application.CorrectProgressionUseCase;
import com.minduel.progression.application.CorrectProgressionUseCase.CorrectionCommand;
import com.minduel.progression.application.CorrectProgressionUseCase.CorrectionResult;
import com.minduel.progression.application.ProgressionTotalAdjustmentPort;
import com.minduel.progression.domain.Experience;
import com.minduel.progression.domain.ExperienceAward;
import com.minduel.progression.domain.ExperienceAwardRepository;
import com.minduel.progression.domain.ParticipantProgression;
import com.minduel.progression.domain.ParticipantProgressionRepository;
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
 * Ticket 1354: administrative correction security — dual approval, reason code, immutable audit,
 * and no rewrite of award history (KB §16.3).
 */
@DisplayName("1354 ProgressionCorrectionSecurity")
final class ProgressionCorrectionSecurityTest {
    private static final Instant T0 = Instant.parse("2026-07-25T18:00:00Z");
    private static final Clock CLOCK = Clock.fixed(T0, ZoneOffset.UTC);

    private InMemoryAwards awards;
    private InMemoryProgressions progressions;
    private ImmutableIntegrity integrity;
    private CorrectProgressionUseCase useCase;
    private UUID requester;
    private UUID approver;
    private UUID accountId;

    @BeforeEach
    void setUp() {
        awards = new InMemoryAwards();
        progressions = new InMemoryProgressions();
        integrity = new ImmutableIntegrity();
        useCase = new CorrectProgressionUseCase(
                awards, progressions, integrity, progressions, CLOCK);
        requester = UUID.randomUUID();
        approver = UUID.randomUUID();
        accountId = UUID.randomUUID();
        progressions.create(new ParticipantProgression(
                accountId, new BigDecimal("20.50"), (short) 0, 1L, T0));
    }

    @Test
    void dualApprovalRequiredOnCommandAndDomainAudit() {
        ExperienceAward award = awards.create(appliedAward());

        assertThrows(
                IllegalArgumentException.class,
                () -> new CorrectionCommand(award, requester, requester, "INTEGRITY_REVIEW", true));

        assertThrows(
                IllegalArgumentException.class,
                () -> new ProgressionIntegrityAction(
                        UUID.randomUUID(),
                        award.id(),
                        "CORRECTION",
                        "INTEGRITY_REVIEW",
                        requester,
                        requester,
                        T0));

        assertThrows(
                IllegalArgumentException.class,
                () -> new ProgressionIntegrityAction(
                        UUID.randomUUID(),
                        award.id(),
                        "CORRECTION",
                        "INTEGRITY_REVIEW",
                        requester,
                        null,
                        T0));
    }

    @Test
    void reasonCodeRequiredAndBounded() {
        ExperienceAward award = awards.create(appliedAward());
        assertThrows(
                IllegalArgumentException.class,
                () -> new CorrectionCommand(award, requester, approver, " ", true));
        assertThrows(
                IllegalArgumentException.class,
                () -> new CorrectionCommand(award, requester, approver, "x".repeat(61), true));
    }

    @Test
    void successfulCorrectionUsesDistinctApproverAndImmutableAuditTrail() {
        ExperienceAward award = awards.create(appliedAward());
        ExperienceAward historySnapshot = copyAward(award);

        CorrectionResult result = useCase.correct(new CorrectionCommand(
                award, requester, approver, "FRAUD_CLAWBACK", true));

        assertNotEquals(requester, approver);
        assertEquals(requester, result.correctionAudit().requestedBy());
        assertEquals(approver, result.correctionAudit().approvedBy());
        assertEquals(CorrectProgressionUseCase.ACTION_CORRECTION, result.correctionAudit().action());
        assertEquals("FRAUD_CLAWBACK", result.correctionAudit().reasonCode());
        assertNotNull(result.reversalAudit());
        assertEquals(CorrectProgressionUseCase.ACTION_REVERSAL, result.reversalAudit().action());
        assertEquals(requester, result.reversalAudit().requestedBy());
        assertEquals(approver, result.reversalAudit().approvedBy());

        // Award history fields immutable
        assertTrue(result.historyUnedited());
        assertFalse(useCase.rewritesAwardHistory(historySnapshot, result.awardAfter()));
        assertEquals(historySnapshot.amount(), result.awardAfter().amount());
        assertEquals(historySnapshot.previousTotal(), result.awardAfter().previousTotal());
        assertEquals(historySnapshot.newTotal(), result.awardAfter().newTotal());
        assertEquals("REVERSED", result.awardAfter().status());

        // Compensating total change only
        assertEquals(new BigDecimal("-0.50"), result.compensatingDelta());
        assertEquals(Experience.of("20.50"), result.previousVisibleTotal());
        assertEquals(Experience.of("20.00"), result.newVisibleTotal());
        assertEquals(
                new BigDecimal("20.00"),
                progressions.findByAccountId(accountId).orElseThrow().totalExperience());

        assertEquals(2, integrity.all().size());
        // Audit records cannot be updated or deleted
        ProgressionIntegrityAction correction = result.correctionAudit();
        assertThrows(UnsupportedOperationException.class, () -> integrity.update(correction));
        assertThrows(UnsupportedOperationException.class, () -> integrity.delete(correction.id()));
        assertThrows(UnsupportedOperationException.class, () -> integrity.update(result.reversalAudit()));
        assertThrows(UnsupportedOperationException.class, () -> integrity.delete(result.reversalAudit().id()));
    }

    @Test
    void domainRejectsSameActorApprovalEvenIfUseCaseBypassed() {
        UUID same = UUID.randomUUID();
        assertThrows(
                IllegalArgumentException.class,
                () -> new ProgressionIntegrityAction(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        "CORRECTION",
                        "REASON",
                        same,
                        same,
                        T0));
        assertThrows(
                IllegalArgumentException.class,
                () -> new ProgressionIntegrityAction(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        "REVERSAL",
                        "REASON",
                        same,
                        same,
                        T0));
    }

    @Test
    void noteOnlyCorrectionStillRequiresDualApprovalAndLeavesTotals() {
        ExperienceAward award = awards.create(appliedAward());
        CorrectionResult result = useCase.correct(new CorrectionCommand(
                award, requester, approver, "NOTE_ONLY", false));

        assertEquals(CorrectProgressionUseCase.ACTION_CORRECTION, result.correctionAudit().action());
        assertEquals(approver, result.correctionAudit().approvedBy());
        assertEquals("APPLIED", result.awardAfter().status());
        assertEquals(Experience.of("20.50"), result.newVisibleTotal());
        assertEquals(1, integrity.all().size());
    }

    private ExperienceAward appliedAward() {
        return new ExperienceAward(
                UUID.randomUUID(),
                UUID.randomUUID(),
                accountId,
                new BigDecimal("0.50"),
                new BigDecimal("20.00"),
                new BigDecimal("20.50"),
                "APPLIED",
                "progression-v1",
                T0.minusSeconds(200),
                T0.minusSeconds(180));
    }

    private static ExperienceAward copyAward(ExperienceAward award) {
        return new ExperienceAward(
                award.id(),
                award.battleId(),
                award.accountId(),
                award.amount(),
                award.previousTotal(),
                award.newTotal(),
                award.status(),
                award.ruleVersion(),
                award.createdAt(),
                award.appliedAt());
    }

    private static final class InMemoryAwards implements ExperienceAwardRepository {
        private final Map<UUID, ExperienceAward> byId = new ConcurrentHashMap<>();

        @Override
        public ExperienceAward create(ExperienceAward award) {
            byId.put(award.id(), award);
            return award;
        }

        @Override
        public Optional<ExperienceAward> findByBattleAndAccount(UUID battleId, UUID accountId) {
            return byId.values().stream()
                    .filter(a -> a.battleId().equals(battleId) && a.accountId().equals(accountId))
                    .findFirst();
        }

        @Override
        public List<ExperienceAward> findAccountAwards(UUID accountId) {
            return List.of();
        }

        @Override
        public List<ExperienceAward> findPendingAwards() {
            return List.of();
        }

        @Override
        public boolean transition(UUID awardId, String expectedStatus, String nextStatus, Instant appliedAt) {
            ExperienceAward current = byId.get(awardId);
            if (current == null || !current.status().equals(expectedStatus)) {
                return false;
            }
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
                    appliedAt);
            byId.put(awardId, next);
            return true;
        }
    }

    private static final class InMemoryProgressions
            implements ParticipantProgressionRepository, ProgressionTotalAdjustmentPort {
        private final Map<UUID, ParticipantProgression> byAccount = new ConcurrentHashMap<>();

        @Override
        public ParticipantProgression create(ParticipantProgression progression) {
            byAccount.put(progression.accountId(), progression);
            return progression;
        }

        @Override
        public Optional<ParticipantProgression> findByAccountId(UUID accountId) {
            return Optional.ofNullable(byAccount.get(accountId));
        }

        @Override
        public List<ParticipantProgression> findByTitle(short titleIndex) {
            return List.of();
        }

        @Override
        public boolean applyExperience(
                UUID accountId, long expectedVersion, BigDecimal amount, short nextTitleIndex) {
            return false;
        }

        @Override
        public boolean applyCompensatingAdjustment(
                UUID accountId, long expectedVersion, BigDecimal signedDelta, short nextTitleIndex) {
            ParticipantProgression current = byAccount.get(accountId);
            if (current == null || current.version() != expectedVersion) {
                return false;
            }
            byAccount.put(
                    accountId,
                    new ParticipantProgression(
                            accountId,
                            current.totalExperience().add(signedDelta),
                            nextTitleIndex,
                            current.version() + 1,
                            T0));
            return true;
        }
    }

    private static final class ImmutableIntegrity implements ProgressionIntegrityActionRepository {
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
