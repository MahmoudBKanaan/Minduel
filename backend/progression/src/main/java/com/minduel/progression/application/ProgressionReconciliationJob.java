package com.minduel.progression.application;

import com.minduel.progression.application.ExperienceUpdatedPublisher.ExperienceUpdatedNotification;
import com.minduel.progression.domain.Experience;
import com.minduel.progression.domain.ExperienceAward;
import com.minduel.progression.domain.ExperienceAwardRepository;
import com.minduel.progression.domain.ParticipantProgression;
import com.minduel.progression.domain.ParticipantProgressionRepository;
import com.minduel.progression.domain.ProgressionTitle;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Applies pending eligible experience awards after progression is re-enabled (KB kill-switch /
 * FR-035 reconciliation).
 *
 * <p>Each award is applied idempotently ({@code PENDING → APPLIED} once). {@code EXPERIENCE_UPDATED}
 * is published only after a successful apply is scheduled for after-commit.
 */
@Component
public class ProgressionReconciliationJob {
    private final ExperienceAwardRepository awards;
    private final ParticipantProgressionRepository progressions;
    private final ProgressionKillSwitchPolicy killSwitchPolicy;
    private final ExperienceUpdatedPublisher experienceUpdatedPublisher;
    private final TitleService titleService;
    private final Clock clock;

    public ProgressionReconciliationJob(
            ExperienceAwardRepository awards,
            ParticipantProgressionRepository progressions,
            ProgressionKillSwitchPolicy killSwitchPolicy,
            ExperienceUpdatedPublisher experienceUpdatedPublisher,
            TitleService titleService,
            Clock clock) {
        this.awards = Objects.requireNonNull(awards, "awards");
        this.progressions = Objects.requireNonNull(progressions, "progressions");
        this.killSwitchPolicy = Objects.requireNonNull(killSwitchPolicy, "killSwitchPolicy");
        this.experienceUpdatedPublisher =
                Objects.requireNonNull(experienceUpdatedPublisher, "experienceUpdatedPublisher");
        this.titleService = Objects.requireNonNull(titleService, "titleService");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public record ApplyOutcome(
            UUID awardId,
            boolean applied,
            boolean skipped,
            String skipReason,
            ExperienceAward awardAfter) {}

    public record ReconciliationReport(
            int pendingScanned,
            int applied,
            int skipped,
            List<ApplyOutcome> outcomes) {}

    /**
     * Scans {@code PENDING} awards and applies those eligible under the kill switch. HELD awards are
     * never selected by {@link ExperienceAwardRepository#findPendingAwards()}.
     */
    @Transactional
    public ReconciliationReport reconcileEligiblePendingAwards() {
        if (killSwitchPolicy.isProgressionDisabled()) {
            List<ExperienceAward> pending = awards.findPendingAwards();
            List<ApplyOutcome> outcomes = pending.stream()
                    .map(a -> new ApplyOutcome(a.id(), false, true, "PROGRESSION_DISABLED", a))
                    .toList();
            return new ReconciliationReport(pending.size(), 0, pending.size(), outcomes);
        }

        List<ExperienceAward> pending = awards.findPendingAwards();
        List<ApplyOutcome> outcomes = new ArrayList<>(pending.size());
        int applied = 0;
        int skipped = 0;

        for (ExperienceAward award : pending) {
            ApplyOutcome outcome = applyOne(award);
            outcomes.add(outcome);
            if (outcome.applied()) {
                applied++;
            } else if (outcome.skipped()) {
                skipped++;
            }
        }
        return new ReconciliationReport(pending.size(), applied, skipped, List.copyOf(outcomes));
    }

    /**
     * Idempotent apply of a single pending award. Safe to retry: already {@code APPLIED} rows are
     * skipped without double-crediting.
     */
    @Transactional
    public ApplyOutcome applyPendingAward(UUID battleId, UUID accountId) {
        Objects.requireNonNull(battleId, "battleId");
        Objects.requireNonNull(accountId, "accountId");
        ExperienceAward award = awards
                .findByBattleAndAccount(battleId, accountId)
                .orElseThrow(() -> new IllegalArgumentException("award not found"));
        return applyOne(award);
    }

    private ApplyOutcome applyOne(ExperienceAward award) {
        if ("APPLIED".equals(award.status())) {
            return new ApplyOutcome(award.id(), false, true, "ALREADY_APPLIED", award);
        }
        if ("HELD".equals(award.status())) {
            return new ApplyOutcome(award.id(), false, true, "HELD_FOR_REVIEW", award);
        }
        if ("REVERSED".equals(award.status())) {
            return new ApplyOutcome(award.id(), false, true, "REVERSED", award);
        }
        if (!"PENDING".equals(award.status())) {
            return new ApplyOutcome(award.id(), false, true, "UNSUPPORTED_STATUS", award);
        }
        if (killSwitchPolicy.isProgressionDisabled()) {
            return new ApplyOutcome(award.id(), false, true, "PROGRESSION_DISABLED", award);
        }

        Instant now = clock.instant();
        boolean transitioned = awards.transition(award.id(), "PENDING", "APPLIED", now);
        if (!transitioned) {
            ExperienceAward latest = awards
                    .findByBattleAndAccount(award.battleId(), award.accountId())
                    .orElse(award);
            if ("APPLIED".equals(latest.status())) {
                return new ApplyOutcome(award.id(), false, true, "ALREADY_APPLIED", latest);
            }
            if ("HELD".equals(latest.status())) {
                return new ApplyOutcome(award.id(), false, true, "HELD_FOR_REVIEW", latest);
            }
            return new ApplyOutcome(award.id(), false, true, "CONCURRENT_TRANSITION", latest);
        }

        BigDecimal amount = award.amount();
        ParticipantProgression progression = progressions
                .findByAccountId(award.accountId())
                .orElseGet(() -> progressions.create(new ParticipantProgression(
                        award.accountId(), Experience.MIN, (short) 0, 0L, now)));

        Experience previousVisible = Experience.of(progression.totalExperience());
        Experience appliedDelta = previousVisible.clampedDelta(Experience.of(amount));
        Experience newVisible = previousVisible.addExact(appliedDelta);
        short nextTitle = ProgressionTitle.fromTotalExperience(newVisible).indexAsShort();

        if (!appliedDelta.isZero()) {
            boolean updated = progressions.applyExperience(
                    award.accountId(),
                    progression.version(),
                    appliedDelta.value(),
                    nextTitle);
            if (!updated) {
                throw new IllegalStateException(
                        "concurrent progression update for account " + award.accountId());
            }
        }

        ExperienceAward appliedAward = new ExperienceAward(
                award.id(),
                award.battleId(),
                award.accountId(),
                award.amount(),
                award.previousTotal(),
                award.newTotal(),
                "APPLIED",
                award.ruleVersion(),
                award.createdAt(),
                now);

        experienceUpdatedPublisher.publishAfterCommit(new ExperienceUpdatedNotification(
                award.battleId(),
                award.accountId(),
                award.id(),
                previousVisible.value(),
                appliedDelta.value(),
                newVisible.value(),
                titleService.eventTitleKey(newVisible),
                award.ruleVersion()));

        return new ApplyOutcome(award.id(), true, false, null, appliedAward);
    }
}
