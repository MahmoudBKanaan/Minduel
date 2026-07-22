package com.minduel.profile.application;

import com.minduel.profile.application.port.SeverePairExclusionPort;
import com.minduel.profile.domain.BlockEdgeRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Pair eligibility for discovery, competition recommendation and matching (KB BR-005 / matching
 * rules). Rejects either-direction active blocks and active severe pair exclusions before those
 * flows proceed.
 */
@Service
public class PairEligibilityService {
    public enum Purpose {
        DISCOVERY,
        RECOMMENDATION,
        MATCHING
    }

    public enum IneligibilityReason {
        SAME_ACCOUNT,
        ACTIVE_BLOCK,
        SEVERE_PAIR_EXCLUSION
    }

    private final BlockEdgeRepository blocks;
    private final SeverePairExclusionPort severeExclusions;
    private final Clock clock;

    public PairEligibilityService(
            BlockEdgeRepository blocks, SeverePairExclusionPort severeExclusions, Clock clock) {
        this.blocks = Objects.requireNonNull(blocks, "blocks");
        this.severeExclusions = Objects.requireNonNull(severeExclusions, "severeExclusions");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public boolean isEligible(UUID accountA, UUID accountB, Purpose purpose) {
        return evaluate(accountA, accountB, purpose).eligible();
    }

    public PairEligibilityResult evaluate(UUID accountA, UUID accountB, Purpose purpose) {
        Objects.requireNonNull(accountA, "accountA");
        Objects.requireNonNull(accountB, "accountB");
        Objects.requireNonNull(purpose, "purpose");
        Instant at = clock.instant();

        if (accountA.equals(accountB)) {
            return PairEligibilityResult.ineligible(IneligibilityReason.SAME_ACCOUNT, purpose);
        }
        // Either-direction block: repository checks both orientations.
        if (blocks.existsActiveBetween(accountA, accountB)) {
            return PairEligibilityResult.ineligible(IneligibilityReason.ACTIVE_BLOCK, purpose);
        }
        if (severeExclusions.hasActiveSevereExclusion(accountA, accountB, at)) {
            return PairEligibilityResult.ineligible(IneligibilityReason.SEVERE_PAIR_EXCLUSION, purpose);
        }
        return PairEligibilityResult.eligible(purpose);
    }

    /** Convenience for discovery / recommendation / matching call sites. */
    public void requireEligible(UUID accountA, UUID accountB, Purpose purpose) {
        PairEligibilityResult result = evaluate(accountA, accountB, purpose);
        if (!result.eligible()) {
            throw new ObjectForbiddenException();
        }
    }

    public record PairEligibilityResult(
            boolean eligible, Optional<IneligibilityReason> reason, Purpose purpose) {
        public PairEligibilityResult {
            reason = reason == null ? Optional.empty() : reason;
            Objects.requireNonNull(purpose, "purpose");
            if (eligible && reason.isPresent()) {
                throw new IllegalArgumentException("eligible result cannot carry a reason");
            }
            if (!eligible && reason.isEmpty()) {
                throw new IllegalArgumentException("ineligible result requires a reason");
            }
        }

        public static PairEligibilityResult eligible(Purpose purpose) {
            return new PairEligibilityResult(true, Optional.empty(), purpose);
        }

        public static PairEligibilityResult ineligible(IneligibilityReason reason, Purpose purpose) {
            return new PairEligibilityResult(false, Optional.of(reason), purpose);
        }
    }
}
