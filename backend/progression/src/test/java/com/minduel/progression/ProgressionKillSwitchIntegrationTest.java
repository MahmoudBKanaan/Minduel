package com.minduel.progression;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.progression.application.AwardExperienceUseCase;
import com.minduel.progression.application.AwardExperienceUseCase.AwardCommand;
import com.minduel.progression.application.AwardExperienceUseCase.AwardResult;
import com.minduel.progression.application.ExperienceCalculator;
import com.minduel.progression.application.ExperienceCalculator.OutcomeClass;
import com.minduel.progression.application.ExperienceUpdatedPublisher;
import com.minduel.progression.application.ExperienceUpdatedPublisher.ExperienceUpdatedNotification;
import com.minduel.progression.application.ProgressionKillSwitchPolicy;
import com.minduel.progression.application.ProgressionKillSwitchPolicy.Disposition;
import com.minduel.progression.application.ProgressionReconciliationJob;
import com.minduel.progression.application.ProgressionReconciliationJob.ReconciliationReport;
import com.minduel.progression.application.TitleService;
import com.minduel.progression.domain.Experience;
import com.minduel.progression.domain.ExperienceAward;
import com.minduel.progression.domain.ExperienceAwardRepository;
import com.minduel.progression.domain.ParticipantProgression;
import com.minduel.progression.domain.ParticipantProgressionRepository;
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
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Ticket 1352: kill-switch integration — finalisation stores PENDING awards; reconciliation applies
 * them after progression is re-enabled (KB FR-047 / BR-054 / FR-035).
 */
@DisplayName("1352 ProgressionKillSwitchIntegration")
final class ProgressionKillSwitchIntegrationTest {
    private static final Instant T0 = Instant.parse("2026-07-25T16:00:00Z");
    private static final Clock CLOCK = Clock.fixed(T0, ZoneOffset.UTC);

    @Test
    void pendingAwardWhileDisabledThenReconcileWhenEnabled() {
        InMemoryAwards awards = new InMemoryAwards();
        InMemoryProgressions progressions = new InMemoryProgressions();
        RecordingPublisher publisher = new RecordingPublisher();
        AtomicBoolean progressionEnabled = new AtomicBoolean(false);

        UUID accountId = UUID.randomUUID();
        UUID battleId = UUID.randomUUID();
        progressions.create(new ParticipantProgression(
                accountId, new BigDecimal("12.00"), (short) 0, 0L, T0));

        ProgressionKillSwitchPolicy killSwitch =
                new ProgressionKillSwitchPolicy(progressionEnabled::get);

        AwardExperienceUseCase awardUseCase = new AwardExperienceUseCase(
                awards,
                progressions,
                new ExperienceCalculator(),
                killSwitch,
                CLOCK);

        // Finalise while progression is disabled
        AwardResult pending = awardUseCase.award(new AwardCommand(
                battleId, accountId, OutcomeClass.WINNER, 75, "progression-v1"));

        assertEquals(Disposition.HOLD_PENDING, pending.disposition());
        assertEquals("PENDING", pending.award().status());
        assertNull(pending.award().appliedAt());
        assertFalse(pending.visibleTotalChanged());
        assertEquals(new BigDecimal("0.75"), pending.appliedAmount());
        assertEquals(Experience.of("12.00"), pending.newVisibleTotal());
        assertEquals(new BigDecimal("12.75"), pending.award().newTotal());
        assertEquals(
                new BigDecimal("12.00"),
                progressions.findByAccountId(accountId).orElseThrow().totalExperience());
        assertEquals(0L, progressions.findByAccountId(accountId).orElseThrow().version());
        assertEquals(1, awards.findPendingAwards().size());
        assertTrue(publisher.notifications().isEmpty());

        // Reconciliation while still disabled must not apply
        ProgressionReconciliationJob jobWhileDisabled = new ProgressionReconciliationJob(
                awards, progressions, killSwitch, publisher, new TitleService(), CLOCK);
        ReconciliationReport blocked = jobWhileDisabled.reconcileEligiblePendingAwards();
        assertEquals(1, blocked.pendingScanned());
        assertEquals(0, blocked.applied());
        assertEquals(1, blocked.skipped());
        assertEquals("PROGRESSION_DISABLED", blocked.outcomes().get(0).skipReason());
        assertEquals(
                new BigDecimal("12.00"),
                progressions.findByAccountId(accountId).orElseThrow().totalExperience());
        assertTrue(publisher.notifications().isEmpty());

        // Re-enable progression and reconcile
        progressionEnabled.set(true);
        ProgressionReconciliationJob jobEnabled = new ProgressionReconciliationJob(
                awards, progressions, killSwitch, publisher, new TitleService(), CLOCK);
        ReconciliationReport applied = jobEnabled.reconcileEligiblePendingAwards();

        assertEquals(1, applied.pendingScanned());
        assertEquals(1, applied.applied());
        assertEquals(0, applied.skipped());
        assertTrue(applied.outcomes().get(0).applied());
        assertEquals("APPLIED", applied.outcomes().get(0).awardAfter().status());

        ParticipantProgression live = progressions.findByAccountId(accountId).orElseThrow();
        assertEquals(new BigDecimal("12.75"), live.totalExperience());
        assertEquals(1L, live.version());
        assertEquals(0, awards.findPendingAwards().size());
        assertEquals(
                "APPLIED",
                awards.findByBattleAndAccount(battleId, accountId).orElseThrow().status());

        assertEquals(1, publisher.notifications().size());
        ExperienceUpdatedNotification note = publisher.notifications().get(0);
        assertEquals(battleId, note.battleId());
        assertEquals(accountId, note.accountId());
        assertEquals(new BigDecimal("12.00"), note.previousTotal());
        assertEquals(new BigDecimal("0.75"), note.gain());
        assertEquals(new BigDecimal("12.75"), note.newTotal());

        // Second reconciliation is a no-op
        publisher.notifications().clear();
        ReconciliationReport again = jobEnabled.reconcileEligiblePendingAwards();
        assertEquals(0, again.pendingScanned());
        assertEquals(0, again.applied());
        assertTrue(publisher.notifications().isEmpty());
        assertEquals(1L, progressions.findByAccountId(accountId).orElseThrow().version());
    }

    @Test
    void multiplePendingAwardsReconcileIndependentlyAfterEnable() {
        InMemoryAwards awards = new InMemoryAwards();
        InMemoryProgressions progressions = new InMemoryProgressions();
        RecordingPublisher publisher = new RecordingPublisher();
        AtomicBoolean enabled = new AtomicBoolean(false);
        ProgressionKillSwitchPolicy killSwitch = new ProgressionKillSwitchPolicy(enabled::get);

        UUID accountA = UUID.randomUUID();
        UUID accountB = UUID.randomUUID();
        progressions.create(new ParticipantProgression(
                accountA, new BigDecimal("1.00"), (short) 0, 0L, T0));
        progressions.create(new ParticipantProgression(
                accountB, new BigDecimal("2.00"), (short) 0, 0L, T0));

        AwardExperienceUseCase awardUseCase = new AwardExperienceUseCase(
                awards, progressions, new ExperienceCalculator(), killSwitch, CLOCK);
        awardUseCase.award(new AwardCommand(
                UUID.randomUUID(), accountA, OutcomeClass.WINNER, 40, "progression-v1"));
        awardUseCase.award(new AwardCommand(
                UUID.randomUUID(), accountB, OutcomeClass.WINNER, 60, "progression-v1"));
        assertEquals(2, awards.findPendingAwards().size());

        enabled.set(true);
        ProgressionReconciliationJob job = new ProgressionReconciliationJob(
                awards, progressions, killSwitch, publisher, new TitleService(), CLOCK);
        ReconciliationReport report = job.reconcileEligiblePendingAwards();

        assertEquals(2, report.applied());
        assertEquals(new BigDecimal("1.40"), progressions.findByAccountId(accountA).orElseThrow().totalExperience());
        assertEquals(new BigDecimal("2.60"), progressions.findByAccountId(accountB).orElseThrow().totalExperience());
        assertEquals(2, publisher.notifications().size());
    }

    private static final class RecordingPublisher implements ExperienceUpdatedPublisher {
        private final List<ExperienceUpdatedNotification> notifications = new CopyOnWriteArrayList<>();

        @Override
        public void publishAfterCommit(ExperienceUpdatedNotification notification) {
            notifications.add(notification);
        }

        List<ExperienceUpdatedNotification> notifications() {
            return notifications;
        }
    }

    private static final class InMemoryAwards implements ExperienceAwardRepository {
        private final Map<UUID, ExperienceAward> byId = new ConcurrentHashMap<>();
        private final Map<String, ExperienceAward> byBattleAccount = new ConcurrentHashMap<>();

        @Override
        public ExperienceAward create(ExperienceAward award) {
            byId.put(award.id(), award);
            byBattleAccount.put(key(award.battleId(), award.accountId()), award);
            return award;
        }

        @Override
        public Optional<ExperienceAward> findByBattleAndAccount(UUID battleId, UUID accountId) {
            return Optional.ofNullable(byBattleAccount.get(key(battleId, accountId)));
        }

        @Override
        public List<ExperienceAward> findAccountAwards(UUID accountId) {
            return byId.values().stream().filter(a -> a.accountId().equals(accountId)).toList();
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
            byBattleAccount.put(key(next.battleId(), next.accountId()), next);
            return true;
        }

        private static String key(UUID battleId, UUID accountId) {
            return battleId + ":" + accountId;
        }
    }

    private static final class InMemoryProgressions implements ParticipantProgressionRepository {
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
            return new ArrayList<>();
        }

        @Override
        public boolean applyExperience(
                UUID accountId, long expectedVersion, BigDecimal amount, short nextTitleIndex) {
            ParticipantProgression current = byAccount.get(accountId);
            if (current == null || current.version() != expectedVersion) {
                return false;
            }
            byAccount.put(
                    accountId,
                    new ParticipantProgression(
                            accountId,
                            current.totalExperience().add(amount),
                            nextTitleIndex,
                            current.version() + 1,
                            T0));
            return true;
        }
    }
}
