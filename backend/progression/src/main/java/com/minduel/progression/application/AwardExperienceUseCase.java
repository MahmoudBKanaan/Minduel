package com.minduel.progression.application;

import com.minduel.progression.application.ExperienceCalculator.OutcomeClass;
import com.minduel.progression.application.ProgressionKillSwitchPolicy.Disposition;
import com.minduel.progression.domain.Experience;
import com.minduel.progression.domain.ExperienceAward;
import com.minduel.progression.domain.ExperienceAwardRepository;
import com.minduel.progression.domain.ParticipantProgression;
import com.minduel.progression.domain.ParticipantProgressionRepository;
import com.minduel.progression.domain.ProgressionTitle;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Inserts a unique experience award and updates progression once in the same finalisation
 * transaction (KB BR-034 / FR-035 / §14.8).
 *
 * <p>When {@link ProgressionKillSwitchPolicy} holds awards, the row is stored as {@code PENDING}
 * and visible totals are not changed.
 */
@Service
public class AwardExperienceUseCase {
    private final ExperienceAwardRepository awards;
    private final ParticipantProgressionRepository progressions;
    private final ExperienceCalculator calculator;
    private final ProgressionKillSwitchPolicy killSwitchPolicy;
    private final Clock clock;

    public AwardExperienceUseCase(
            ExperienceAwardRepository awards,
            ParticipantProgressionRepository progressions,
            ExperienceCalculator calculator,
            ProgressionKillSwitchPolicy killSwitchPolicy,
            Clock clock) {
        this.awards = Objects.requireNonNull(awards, "awards");
        this.progressions = Objects.requireNonNull(progressions, "progressions");
        this.calculator = Objects.requireNonNull(calculator, "calculator");
        this.killSwitchPolicy = Objects.requireNonNull(killSwitchPolicy, "killSwitchPolicy");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public record AwardCommand(
            UUID battleId,
            UUID accountId,
            OutcomeClass outcomeClass,
            int winnerAdjustedScore,
            String ruleVersion) {
        public AwardCommand {
            Objects.requireNonNull(battleId, "battleId");
            Objects.requireNonNull(accountId, "accountId");
            Objects.requireNonNull(outcomeClass, "outcomeClass");
            Objects.requireNonNull(ruleVersion, "ruleVersion");
            if (ruleVersion.isBlank() || ruleVersion.length() > 40) {
                throw new IllegalArgumentException("ruleVersion must contain 1..40 characters");
            }
        }
    }

    public record AwardResult(
            ExperienceAward award,
            boolean alreadyAwarded,
            boolean visibleTotalChanged,
            BigDecimal theoreticalGain,
            BigDecimal appliedAmount,
            Experience previousTotal,
            Experience newVisibleTotal,
            ProgressionTitle title,
            Disposition disposition) {}

    /**
     * Idempotent award path for one account in one battle. Must run inside the battle finalisation
     * transaction with the unique battle/account award constraint.
     */
    @Transactional
    public AwardResult award(AwardCommand command) {
        Objects.requireNonNull(command, "command");
        Instant now = clock.instant();

        Optional<ExperienceAward> existing =
                awards.findByBattleAndAccount(command.battleId(), command.accountId());
        if (existing.isPresent()) {
            ExperienceAward prior = existing.get();
            Experience previous = Experience.of(prior.previousTotal());
            Experience visible = Experience.of(prior.newTotal());
            if ("PENDING".equals(prior.status()) || "HELD".equals(prior.status())) {
                // Pending means totals were not visibly applied
                ParticipantProgression live = progressions
                        .findByAccountId(command.accountId())
                        .orElseGet(() -> emptyProgression(command.accountId(), now));
                visible = Experience.of(live.totalExperience());
            }
            return new AwardResult(
                    prior,
                    true,
                    false,
                    prior.amount(),
                    prior.amount(),
                    previous,
                    visible,
                    ProgressionTitle.fromTotalExperience(visible),
                    "APPLIED".equals(prior.status())
                            ? Disposition.APPLY_VISIBLE
                            : Disposition.HOLD_PENDING);
        }

        BigDecimal theoreticalGain =
                calculator.calculate(command.outcomeClass(), command.winnerAdjustedScore());
        Experience theoretical = Experience.of(theoreticalGain);

        ParticipantProgression progression = progressions
                .findByAccountId(command.accountId())
                .orElseGet(() -> progressions.create(emptyProgression(command.accountId(), now)));

        Experience previous = Experience.of(progression.totalExperience());
        Experience applied = previous.clampedDelta(theoretical);
        Experience prospectiveNew = previous.addExact(applied);

        Disposition disposition = killSwitchPolicy.disposition();
        boolean applyVisible = disposition == Disposition.APPLY_VISIBLE && !applied.isZero();

        String status = disposition == Disposition.APPLY_VISIBLE ? "APPLIED" : "PENDING";
        Instant appliedAt = disposition == Disposition.APPLY_VISIBLE ? now : null;

        // Zero-gain outcomes still record an idempotent award row so finalisation is auditable
        // and unique under (battle_id, account_id).
        ExperienceAward award = awards.create(new ExperienceAward(
                UUID.randomUUID(),
                command.battleId(),
                command.accountId(),
                applied.value(),
                previous.value(),
                prospectiveNew.value(),
                status,
                command.ruleVersion(),
                now,
                appliedAt));

        Experience newVisible = previous;
        ProgressionTitle title = ProgressionTitle.fromTotalExperience(previous);

        if (applyVisible) {
            short nextTitle = ProgressionTitle.fromTotalExperience(prospectiveNew).indexAsShort();
            boolean updated = progressions.applyExperience(
                    command.accountId(), progression.version(), applied.value(), nextTitle);
            if (!updated) {
                throw new IllegalStateException(
                        "concurrent progression update for account " + command.accountId());
            }
            newVisible = prospectiveNew;
            title = ProgressionTitle.fromTotalExperience(newVisible);
        } else if (disposition == Disposition.APPLY_VISIBLE && applied.isZero()) {
            // At cap or zero eligibility: award is APPLIED with zero delta; totals unchanged
            newVisible = previous;
            title = ProgressionTitle.fromTotalExperience(previous);
        }

        return new AwardResult(
                award,
                false,
                applyVisible,
                theoreticalGain,
                applied.value(),
                previous,
                newVisible,
                title,
                disposition);
    }

    private static ParticipantProgression emptyProgression(UUID accountId, Instant now) {
        return new ParticipantProgression(accountId, Experience.MIN, (short) 0, 0L, now);
    }
}
