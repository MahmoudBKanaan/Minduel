package com.minduel.progression.application;

import com.minduel.progression.domain.ExperienceAward;
import com.minduel.progression.domain.ExperienceAwardRepository;
import com.minduel.progression.domain.ProgressionIntegrityAction;
import com.minduel.progression.domain.ProgressionIntegrityActionRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Progression fraud controls (KB §16.3).
 *
 * <p>Suspicious awards are moved to {@code HELD} with an immutable integrity audit. Fraud handling
 * <b>must not</b> alter completed peer scores or battle results — only progression award status and
 * integrity actions.
 */
@Component
public final class ProgressionFraudPolicy {
    public static final String ACTION_HOLD = "HOLD";
    public static final String DEFAULT_REASON = "SUSPICIOUS_PROGRESSION_PATTERN";

    private static final Set<String> HOLDABLE = Set.of("PENDING", "APPLIED");

    private final ExperienceAwardRepository awards;
    private final ProgressionIntegrityActionRepository integrityActions;
    private final Clock clock;

    public ProgressionFraudPolicy(
            ExperienceAwardRepository awards,
            ProgressionIntegrityActionRepository integrityActions,
            Clock clock) {
        this.awards = Objects.requireNonNull(awards, "awards");
        this.integrityActions = Objects.requireNonNull(integrityActions, "integrityActions");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public record SuspicionSignals(
            boolean rematchCoolingViolated,
            boolean farmingPatternDetected,
            boolean automationSuspected,
            boolean collusionSuspected,
            boolean operatorFlagged) {
        public boolean any() {
            return rematchCoolingViolated
                    || farmingPatternDetected
                    || automationSuspected
                    || collusionSuspected
                    || operatorFlagged;
        }

        public static SuspicionSignals none() {
            return new SuspicionSignals(false, false, false, false, false);
        }

        public static SuspicionSignals operatorFlag() {
            return new SuspicionSignals(false, false, false, false, true);
        }
    }

    public record HoldResult(
            ExperienceAward award,
            boolean held,
            boolean alreadyHeld,
            ProgressionIntegrityAction integrityAction,
            String reasonCode) {}

    /** Evaluates signals only — does not mutate awards or battle/score data. */
    public boolean isSuspicious(SuspicionSignals signals) {
        Objects.requireNonNull(signals, "signals");
        return signals.any();
    }

    /**
     * Places a suspicious award on {@code HELD} and records an immutable HOLD integrity action.
     *
     * <p>Does not touch peer scores, fairness responses, strikes, or battle results. Visible
     * totals already applied are clawed back only through {@link CorrectProgressionUseCase}.
     *
     * @param award award loaded from the progression store
     * @param requestedBy automated fraud actor or operator account that requested the hold
     */
    @Transactional
    public HoldResult holdSuspiciousAward(
            ExperienceAward award, UUID requestedBy, String reasonCode, SuspicionSignals signals) {
        Objects.requireNonNull(award, "award");
        Objects.requireNonNull(requestedBy, "requestedBy");
        Objects.requireNonNull(signals, "signals");
        if (!isSuspicious(signals)) {
            throw new IllegalArgumentException("hold requires at least one suspicion signal");
        }
        String reason = normaliseReason(reasonCode);
        Instant now = clock.instant();

        if ("HELD".equals(award.status())) {
            return new HoldResult(award, false, true, null, reason);
        }
        if ("REVERSED".equals(award.status())) {
            throw new IllegalStateException("cannot hold a reversed award");
        }
        if (!HOLDABLE.contains(award.status())) {
            throw new IllegalStateException("award status cannot be held: " + award.status());
        }

        // Preserve appliedAt when holding an already-applied award (clawback is separate).
        boolean transitioned =
                awards.transition(award.id(), award.status(), "HELD", award.appliedAt());
        if (!transitioned) {
            Optional<ExperienceAward> again =
                    awards.findByBattleAndAccount(award.battleId(), award.accountId());
            if (again.isPresent() && "HELD".equals(again.get().status())) {
                return new HoldResult(again.get(), false, true, null, reason);
            }
            throw new IllegalStateException("concurrent award transition for " + award.id());
        }

        ProgressionIntegrityAction action = integrityActions.record(new ProgressionIntegrityAction(
                UUID.randomUUID(),
                award.id(),
                ACTION_HOLD,
                reason,
                requestedBy,
                null,
                now));

        ExperienceAward held = new ExperienceAward(
                award.id(),
                award.battleId(),
                award.accountId(),
                award.amount(),
                award.previousTotal(),
                award.newTotal(),
                "HELD",
                award.ruleVersion(),
                award.createdAt(),
                award.appliedAt());

        return new HoldResult(held, true, false, action, reason);
    }

    /**
     * Architecture guard: this policy has no ports that can rewrite peer scores or battle results.
     */
    public boolean mutatesPeerScoresOrBattleResults() {
        return false;
    }

    private static String normaliseReason(String reasonCode) {
        if (reasonCode == null || reasonCode.isBlank()) {
            return DEFAULT_REASON;
        }
        String trimmed = reasonCode.strip();
        if (trimmed.length() > 60) {
            throw new IllegalArgumentException("reasonCode must contain 1..60 characters");
        }
        return trimmed;
    }
}
