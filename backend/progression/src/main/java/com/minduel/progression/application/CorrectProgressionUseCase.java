package com.minduel.progression.application;

import com.minduel.progression.domain.Experience;
import com.minduel.progression.domain.ExperienceAward;
import com.minduel.progression.domain.ExperienceAwardRepository;
import com.minduel.progression.domain.ParticipantProgression;
import com.minduel.progression.domain.ParticipantProgressionRepository;
import com.minduel.progression.domain.ProgressionIntegrityAction;
import com.minduel.progression.domain.ProgressionIntegrityActionRepository;
import com.minduel.progression.domain.ProgressionTitle;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Administrative progression correction (KB §16.3).
 *
 * <p>Requires requester, a different approver, reason code and an immutable integrity audit.
 * Corrections apply a compensating total adjustment and may mark the award {@code REVERSED}; they
 * never edit historical award amount/previous/new totals or peer scores / battle results.
 */
@Service
public class CorrectProgressionUseCase {
    public static final String ACTION_CORRECTION = "CORRECTION";
    public static final String ACTION_REVERSAL = "REVERSAL";

    private final ExperienceAwardRepository awards;
    private final ParticipantProgressionRepository progressions;
    private final ProgressionIntegrityActionRepository integrityActions;
    private final ProgressionTotalAdjustmentPort totalAdjustment;
    private final Clock clock;

    public CorrectProgressionUseCase(
            ExperienceAwardRepository awards,
            ParticipantProgressionRepository progressions,
            ProgressionIntegrityActionRepository integrityActions,
            ProgressionTotalAdjustmentPort totalAdjustment,
            Clock clock) {
        this.awards = Objects.requireNonNull(awards, "awards");
        this.progressions = Objects.requireNonNull(progressions, "progressions");
        this.integrityActions = Objects.requireNonNull(integrityActions, "integrityActions");
        this.totalAdjustment = Objects.requireNonNull(totalAdjustment, "totalAdjustment");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public record CorrectionCommand(
            ExperienceAward award,
            UUID requestedBy,
            UUID approvedBy,
            String reasonCode,
            /** When true, reverse the award's contribution if it was applied to visible totals. */
            boolean reverseAppliedAmount) {
        public CorrectionCommand {
            Objects.requireNonNull(award, "award");
            Objects.requireNonNull(requestedBy, "requestedBy");
            Objects.requireNonNull(approvedBy, "approvedBy");
            Objects.requireNonNull(reasonCode, "reasonCode");
            if (requestedBy.equals(approvedBy)) {
                throw new IllegalArgumentException("requester and approver must differ");
            }
            String trimmed = reasonCode.strip();
            if (trimmed.isEmpty() || trimmed.length() > 60) {
                throw new IllegalArgumentException("reasonCode must contain 1..60 characters");
            }
            reasonCode = trimmed;
        }
    }

    public record CorrectionResult(
            ExperienceAward awardAfter,
            ProgressionIntegrityAction correctionAudit,
            ProgressionIntegrityAction reversalAudit,
            BigDecimal compensatingDelta,
            Experience previousVisibleTotal,
            Experience newVisibleTotal,
            boolean historyUnedited) {}

    /**
     * Records dual-approved correction audit and applies compensating adjustment without rewriting
     * award history fields ({@code amount}, {@code previousTotal}, {@code newTotal}).
     */
    @Transactional
    public CorrectionResult correct(CorrectionCommand command) {
        Objects.requireNonNull(command, "command");
        Instant now = clock.instant();
        ExperienceAward award = command.award();

        ProgressionIntegrityAction correctionAudit = integrityActions.record(
                new ProgressionIntegrityAction(
                        UUID.randomUUID(),
                        award.id(),
                        ACTION_CORRECTION,
                        command.reasonCode(),
                        command.requestedBy(),
                        command.approvedBy(),
                        now));

        ParticipantProgression progression = progressions
                .findByAccountId(award.accountId())
                .orElseThrow(() -> new IllegalStateException("progression row missing for account"));

        Experience previousVisible = Experience.of(progression.totalExperience());
        BigDecimal compensatingDelta = BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY);
        ProgressionIntegrityAction reversalAudit = null;
        ExperienceAward awardAfter = award;
        Experience newVisible = previousVisible;

        boolean contributedToVisibleTotal =
                "APPLIED".equals(award.status())
                        || ("HELD".equals(award.status()) && award.appliedAt() != null);

        if (command.reverseAppliedAmount() && contributedToVisibleTotal) {
            BigDecimal clawback = award.amount().min(previousVisible.value()).setScale(2, RoundingMode.UNNECESSARY);
            compensatingDelta = clawback.negate();
            newVisible = Experience.of(previousVisible.value().subtract(clawback));

            short nextTitle = ProgressionTitle.fromTotalExperience(newVisible).indexAsShort();
            if (compensatingDelta.compareTo(BigDecimal.ZERO) != 0) {
                boolean adjusted = totalAdjustment.applyCompensatingAdjustment(
                        award.accountId(),
                        progression.version(),
                        compensatingDelta,
                        nextTitle);
                if (!adjusted) {
                    throw new IllegalStateException("concurrent progression adjustment failed");
                }
            }

            if (!awards.transition(award.id(), award.status(), "REVERSED", award.appliedAt())) {
                throw new IllegalStateException("could not mark award reversed");
            }
            awardAfter = withStatus(award, "REVERSED", award.appliedAt());
            reversalAudit = integrityActions.record(new ProgressionIntegrityAction(
                    UUID.randomUUID(),
                    award.id(),
                    ACTION_REVERSAL,
                    command.reasonCode(),
                    command.requestedBy(),
                    command.approvedBy(),
                    now));
        } else if (command.reverseAppliedAmount()
                && ("PENDING".equals(award.status()) || "HELD".equals(award.status()))) {
            if (!awards.transition(award.id(), award.status(), "REVERSED", null)) {
                throw new IllegalStateException("could not mark award reversed");
            }
            awardAfter = withStatus(award, "REVERSED", null);
            reversalAudit = integrityActions.record(new ProgressionIntegrityAction(
                    UUID.randomUUID(),
                    award.id(),
                    ACTION_REVERSAL,
                    command.reasonCode(),
                    command.requestedBy(),
                    command.approvedBy(),
                    now));
        }

        if (rewritesAwardHistory(award, awardAfter)) {
            throw new IllegalStateException("correction must not rewrite award history fields");
        }

        return new CorrectionResult(
                awardAfter,
                correctionAudit,
                reversalAudit,
                compensatingDelta,
                previousVisible,
                newVisible,
                true);
    }

    /** Guard: corrections never rewrite award historical amount fields. */
    public boolean rewritesAwardHistory(ExperienceAward before, ExperienceAward after) {
        Objects.requireNonNull(before, "before");
        Objects.requireNonNull(after, "after");
        return before.amount().compareTo(after.amount()) != 0
                || before.previousTotal().compareTo(after.previousTotal()) != 0
                || before.newTotal().compareTo(after.newTotal()) != 0;
    }

    private static ExperienceAward withStatus(ExperienceAward award, String status, Instant appliedAt) {
        return new ExperienceAward(
                award.id(),
                award.battleId(),
                award.accountId(),
                award.amount(),
                award.previousTotal(),
                award.newTotal(),
                status,
                award.ruleVersion(),
                award.createdAt(),
                appliedAt);
    }
}
