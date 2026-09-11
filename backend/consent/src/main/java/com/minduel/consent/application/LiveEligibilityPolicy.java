package com.minduel.consent.application;

import com.minduel.consent.application.port.AccountActivityPort;
import com.minduel.consent.domain.AdultEligibilityRepository;
import com.minduel.consent.domain.ConsentDecision;
import com.minduel.consent.domain.ConsentRecord;
import com.minduel.consent.domain.ConsentRecordRepository;
import com.minduel.consent.domain.PolicyType;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Live-queue eligibility: account active, adult gate, current mandatory policies accepted, and
 * matching/profile consent requirements satisfied (KB FR-003 / adult-only live interaction).
 */
@Service
public class LiveEligibilityPolicy {
    private final AccountActivityPort accounts;
    private final AdultEligibilityRepository adultEligibility;
    private final ConsentRecordRepository consents;
    private final PolicySupersessionService supersession;
    private final Clock clock;

    public LiveEligibilityPolicy(
            AccountActivityPort accounts,
            AdultEligibilityRepository adultEligibility,
            ConsentRecordRepository consents,
            PolicySupersessionService supersession,
            Clock clock) {
        this.accounts = Objects.requireNonNull(accounts, "accounts");
        this.adultEligibility = Objects.requireNonNull(adultEligibility, "adultEligibility");
        this.consents = Objects.requireNonNull(consents, "consents");
        this.supersession = Objects.requireNonNull(supersession, "supersession");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public LiveEligibilityResult evaluate(UUID accountId) {
        return evaluate(accountId, clock.instant());
    }

    public LiveEligibilityResult evaluate(UUID accountId, Instant at) {
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(at, "at");

        if (!accounts.isActive(accountId)) {
            return LiveEligibilityResult.ineligible(IneligibilityReason.ACCOUNT_NOT_ACTIVE);
        }
        if (!adultEligibility.isEligibleAt(accountId, at)) {
            return LiveEligibilityResult.ineligible(IneligibilityReason.ADULT_NOT_ELIGIBLE);
        }

        Set<PolicyType> pendingMandatory = supersession.pendingMandatoryReacceptance(accountId, at);
        boolean pendingBasePolicy = pendingMandatory.stream()
                .anyMatch(type -> type != PolicyType.PROFILING && type != PolicyType.MATCHING_USE);
        if (pendingBasePolicy) {
            return LiveEligibilityResult.ineligible(
                    IneligibilityReason.MANDATORY_POLICY_REACCEPTANCE_REQUIRED, pendingMandatory);
        }

        if (!isAccepted(accountId, PolicyType.PROFILING)) {
            return LiveEligibilityResult.ineligible(IneligibilityReason.PROFILING_CONSENT_REQUIRED);
        }
        if (!isAccepted(accountId, PolicyType.MATCHING_USE)) {
            return LiveEligibilityResult.ineligible(IneligibilityReason.MATCHING_USE_CONSENT_REQUIRED);
        }

        if (!pendingMandatory.isEmpty()) {
            return LiveEligibilityResult.ineligible(
                    IneligibilityReason.MANDATORY_POLICY_REACCEPTANCE_REQUIRED, pendingMandatory);
        }

        return LiveEligibilityResult.allowed();
    }

    public boolean isEligible(UUID accountId) {
        return evaluate(accountId).eligible();
    }

    private boolean isAccepted(UUID accountId, PolicyType type) {
        Optional<ConsentRecord> latest = consents.findLatest(accountId, type.name());
        return latest.isPresent() && latest.get().consentDecision() == ConsentDecision.ACCEPT;
    }

    public enum IneligibilityReason {
        ACCOUNT_NOT_ACTIVE,
        ADULT_NOT_ELIGIBLE,
        MANDATORY_POLICY_REACCEPTANCE_REQUIRED,
        PROFILING_CONSENT_REQUIRED,
        MATCHING_USE_CONSENT_REQUIRED
    }

    public record LiveEligibilityResult(
            boolean eligible, Optional<IneligibilityReason> reason, Set<PolicyType> pendingMandatoryPolicies) {
        public LiveEligibilityResult {
            reason = reason == null ? Optional.empty() : reason;
            pendingMandatoryPolicies = pendingMandatoryPolicies == null || pendingMandatoryPolicies.isEmpty()
                    ? Set.of()
                    : Set.copyOf(pendingMandatoryPolicies);
            if (eligible && reason.isPresent()) {
                throw new IllegalArgumentException("eligible result cannot carry a reason");
            }
            if (!eligible && reason.isEmpty()) {
                throw new IllegalArgumentException("ineligible result requires a reason");
            }
        }

        public static LiveEligibilityResult allowed() {
            return new LiveEligibilityResult(true, Optional.empty(), Set.of());
        }

        public static LiveEligibilityResult ineligible(IneligibilityReason reason) {
            return new LiveEligibilityResult(false, Optional.of(reason), Set.of());
        }

        public static LiveEligibilityResult ineligible(
                IneligibilityReason reason, Set<PolicyType> pendingMandatoryPolicies) {
            return new LiveEligibilityResult(false, Optional.of(reason), pendingMandatoryPolicies);
        }
    }
}
