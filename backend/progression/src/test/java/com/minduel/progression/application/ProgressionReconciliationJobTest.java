package com.minduel.progression.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.progression.application.ExperienceUpdatedPublisher.ExperienceUpdatedNotification;
import com.minduel.progression.application.ProgressionReconciliationJob.ReconciliationReport;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("1324 ProgressionReconciliationJob")
final class ProgressionReconciliationJobTest {
    private static final Instant T0 = Instant.parse("2026-07-24T11:00:00Z");
    private static final Clock CLOCK = Clock.fixed(T0, ZoneOffset.UTC);

    private InMemoryAwards awards;
    private InMemoryProgressions progressions;
    private RecordingPublisher publisher;
    private ProgressionReconciliationJob job;

    @BeforeEach
    void setUp() {
        awards = new InMemoryAwards();
        progressions = new InMemoryProgressions();
        publisher = new RecordingPublisher();
        job = new ProgressionReconciliationJob(
                awards,
                progressions,
                ProgressionKillSwitchPolicy.enabled(true),
                publisher,
                new TitleService(),
                CLOCK);
    }

    @Test
    void appliesPendingEligibleAwardsIdempotentlyAndEmitsExperienceUpdated() {
        UUID accountId = UUID.randomUUID();
        progressions.create(new ParticipantProgression(
                accountId, new BigDecimal("5.00"), (short) 0, 0L, T0));
        ExperienceAward pending = awards.create(pendingAward(accountId, "0.40", "5.00", "5.40"));

        ReconciliationReport report = job.reconcileEligiblePendingAwards();
        assertEquals(1, report.applied());
        assertEquals(0, report.skipped());
        assertEquals(1, publisher.notifications().size());
        ExperienceUpdatedNotification note = publisher.notifications().get(0);
        assertEquals(pending.battleId(), note.battleId());
        assertEquals(accountId, note.accountId());
        assertEquals(new BigDecimal("5.00"), note.previousTotal());
        assertEquals(new BigDecimal("0.40"), note.gain());
        assertEquals(new BigDecimal("5.40"), note.newTotal());
        assertEquals(
                new BigDecimal("5.40"),
                progressions.findByAccountId(accountId).orElseThrow().totalExperience());
        assertEquals(
                "APPLIED",
                awards.findByBattleAndAccount(pending.battleId(), accountId).orElseThrow().status());

        // Idempotent second pass
        publisher.notifications().clear();
        ReconciliationReport second = job.reconcileEligiblePendingAwards();
        assertEquals(0, second.pendingScanned());
        assertEquals(0, second.applied());
        assertTrue(publisher.notifications().isEmpty());

        // Direct re-apply also idempotent
        var outcome = job.applyPendingAward(pending.battleId(), accountId);
        assertFalse(outcome.applied());
        assertEquals("ALREADY_APPLIED", outcome.skipReason());
    }

    @Test
    void skipsWhenKillSwitchDisablesProgression() {
        UUID accountId = UUID.randomUUID();
        progressions.create(new ParticipantProgression(
                accountId, new BigDecimal("1.00"), (short) 0, 0L, T0));
        awards.create(pendingAward(accountId, "0.10", "1.00", "1.10"));

        ProgressionReconciliationJob disabledJob = new ProgressionReconciliationJob(
                awards,
                progressions,
                ProgressionKillSwitchPolicy.enabled(false),
                publisher,
                new TitleService(),
                CLOCK);

        ReconciliationReport report = disabledJob.reconcileEligiblePendingAwards();
        assertEquals(1, report.skipped());
        assertEquals(0, report.applied());
        assertTrue(publisher.notifications().isEmpty());
        assertEquals(
                new BigDecimal("1.00"),
                progressions.findByAccountId(accountId).orElseThrow().totalExperience());
    }

    @Test
    void doesNotApplyHeldAwards() {
        // HELD is not returned by findPendingAwards — only PENDING is reconciled
        UUID accountId = UUID.randomUUID();
        ExperienceAward held = new ExperienceAward(
                UUID.randomUUID(),
                UUID.randomUUID(),
                accountId,
                new BigDecimal("0.20"),
                new BigDecimal("0.00"),
                new BigDecimal("0.20"),
                "HELD",
                "progression-v1",
                T0.minusSeconds(10),
                null);
        awards.create(held);
        progressions.create(new ParticipantProgression(
                accountId, new BigDecimal("0.00"), (short) 0, 0L, T0));

        ReconciliationReport report = job.reconcileEligiblePendingAwards();
        assertEquals(0, report.pendingScanned());
        assertTrue(publisher.notifications().isEmpty());
    }

    private static ExperienceAward pendingAward(
            UUID accountId, String amount, String previous, String next) {
        return new ExperienceAward(
                UUID.randomUUID(),
                UUID.randomUUID(),
                accountId,
                new BigDecimal(amount),
                new BigDecimal(previous),
                new BigDecimal(next),
                "PENDING",
                "progression-v1",
                T0.minusSeconds(30),
                null);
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
            byBattleAccount.put(award.battleId() + ":" + award.accountId(), award);
            return award;
        }

        @Override
        public Optional<ExperienceAward> findByBattleAndAccount(UUID battleId, UUID accountId) {
            return Optional.ofNullable(byBattleAccount.get(battleId + ":" + accountId));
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
            byBattleAccount.put(next.battleId() + ":" + next.accountId(), next);
            return true;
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
            ParticipantProgression updated = new ParticipantProgression(
                    accountId,
                    current.totalExperience().add(amount),
                    nextTitleIndex,
                    current.version() + 1,
                    T0);
            byAccount.put(accountId, updated);
            return true;
        }
    }
}
