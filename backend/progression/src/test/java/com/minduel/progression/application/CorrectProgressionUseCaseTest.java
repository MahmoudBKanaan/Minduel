package com.minduel.progression.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.progression.application.CorrectProgressionUseCase.CorrectionCommand;
import com.minduel.progression.application.CorrectProgressionUseCase.CorrectionResult;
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

@DisplayName("1326 CorrectProgressionUseCase")
final class CorrectProgressionUseCaseTest {
    private static final Instant T0 = Instant.parse("2026-07-24T12:00:00Z");
    private static final Clock CLOCK = Clock.fixed(T0, ZoneOffset.UTC);

    private InMemoryAwards awards;
    private InMemoryProgressions progressions;
    private InMemoryIntegrity integrity;
    private CorrectProgressionUseCase useCase;
    private UUID requester;
    private UUID approver;

    @BeforeEach
    void setUp() {
        awards = new InMemoryAwards();
        progressions = new InMemoryProgressions();
        integrity = new InMemoryIntegrity();
        useCase = new CorrectProgressionUseCase(
                awards, progressions, integrity, progressions, CLOCK);
        requester = UUID.randomUUID();
        approver = UUID.randomUUID();
    }

    @Test
    void requiresDifferentApproverAndReason() {
        ExperienceAward award = awards.create(appliedAward(UUID.randomUUID()));
        assertThrows(
                IllegalArgumentException.class,
                () -> new CorrectionCommand(award, requester, requester, "REASON", true));
        assertThrows(
                IllegalArgumentException.class,
                () -> new CorrectionCommand(award, requester, approver, "  ", true));
    }

    @Test
    void dualApprovalCorrectionClawsBackWithoutEditingAwardHistory() {
        UUID accountId = UUID.randomUUID();
        progressions.create(new ParticipantProgression(
                accountId, new BigDecimal("10.50"), (short) 0, 3L, T0));
        ExperienceAward award = awards.create(appliedAward(accountId));

        CorrectionResult result = useCase.correct(new CorrectionCommand(
                award, requester, approver, "INTEGRITY_REVIEW", true));

        assertTrue(result.historyUnedited());
        assertFalse(useCase.rewritesAwardHistory(award, result.awardAfter()));
        assertEquals(award.amount(), result.awardAfter().amount());
        assertEquals(award.previousTotal(), result.awardAfter().previousTotal());
        assertEquals(award.newTotal(), result.awardAfter().newTotal());
        assertEquals("REVERSED", result.awardAfter().status());

        assertEquals(CorrectProgressionUseCase.ACTION_CORRECTION, result.correctionAudit().action());
        assertEquals(requester, result.correctionAudit().requestedBy());
        assertEquals(approver, result.correctionAudit().approvedBy());
        assertNotNull(result.reversalAudit());
        assertEquals(CorrectProgressionUseCase.ACTION_REVERSAL, result.reversalAudit().action());

        assertEquals(new BigDecimal("-0.50"), result.compensatingDelta());
        assertEquals(Experience.of("10.50"), result.previousVisibleTotal());
        assertEquals(Experience.of("10.00"), result.newVisibleTotal());
        assertEquals(
                new BigDecimal("10.00"),
                progressions.findByAccountId(accountId).orElseThrow().totalExperience());
        assertEquals(2, integrity.all().size());
    }

    @Test
    void pendingAwardReversalNeedsNoTotalCompensation() {
        UUID accountId = UUID.randomUUID();
        progressions.create(new ParticipantProgression(
                accountId, new BigDecimal("3.00"), (short) 0, 0L, T0));
        ExperienceAward pending = awards.create(new ExperienceAward(
                UUID.randomUUID(),
                UUID.randomUUID(),
                accountId,
                new BigDecimal("0.80"),
                new BigDecimal("3.00"),
                new BigDecimal("3.80"),
                "PENDING",
                "progression-v1",
                T0.minusSeconds(5),
                null));

        CorrectionResult result = useCase.correct(new CorrectionCommand(
                pending, requester, approver, "FALSE_POSITIVE_HOLD", true));

        assertEquals("REVERSED", result.awardAfter().status());
        assertEquals(0, result.compensatingDelta().compareTo(BigDecimal.ZERO));
        assertEquals(Experience.of("3.00"), result.newVisibleTotal());
        assertEquals(
                new BigDecimal("3.00"),
                progressions.findByAccountId(accountId).orElseThrow().totalExperience());
        assertNotNull(result.correctionAudit());
        assertNotNull(result.reversalAudit());
    }

    @Test
    void correctionAuditWithoutReverseLeavesTotalsUnchanged() {
        UUID accountId = UUID.randomUUID();
        progressions.create(new ParticipantProgression(
                accountId, new BigDecimal("7.00"), (short) 0, 1L, T0));
        ExperienceAward award = awards.create(appliedAward(accountId));

        CorrectionResult result = useCase.correct(new CorrectionCommand(
                award, requester, approver, "NOTE_ONLY", false));

        assertEquals("APPLIED", result.awardAfter().status());
        assertNull(result.reversalAudit());
        assertEquals(Experience.of("7.00"), result.newVisibleTotal());
        assertEquals(1, integrity.all().size());
    }

    private ExperienceAward appliedAward(UUID accountId) {
        return new ExperienceAward(
                UUID.randomUUID(),
                UUID.randomUUID(),
                accountId,
                new BigDecimal("0.50"),
                new BigDecimal("10.00"),
                new BigDecimal("10.50"),
                "APPLIED",
                "progression-v1",
                T0.minusSeconds(120),
                T0.minusSeconds(100));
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
            byBattleAccount.put(next.battleId() + ":" + next.accountId(), next);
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
            BigDecimal next = current.totalExperience().add(signedDelta);
            ParticipantProgression updated = new ParticipantProgression(
                    accountId, next, nextTitleIndex, current.version() + 1, T0);
            byAccount.put(accountId, updated);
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
    }
}
