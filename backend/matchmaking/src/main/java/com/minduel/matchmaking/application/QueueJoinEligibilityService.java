package com.minduel.matchmaking.application;

import com.minduel.matchmaking.application.port.AccountEligibilityPort;
import com.minduel.matchmaking.application.port.AdultPolicyEligibilityPort;
import com.minduel.matchmaking.application.port.AssessmentVectorPort;
import com.minduel.matchmaking.application.port.ChurnCooldownPort;
import com.minduel.matchmaking.application.port.CompetitionJoinabilityPort;
import com.minduel.matchmaking.application.port.ContentBoundaryPort;
import com.minduel.matchmaking.application.port.JoinRateLimitPort;
import com.minduel.matchmaking.application.port.LiveContextPort;
import com.minduel.matchmaking.application.port.MatchingConsentPort;
import com.minduel.matchmaking.application.port.ProtocolCompatibilityPort;
import com.minduel.matchmaking.domain.CommercialRandomMatchingPolicy;
import com.minduel.matchmaking.domain.QueueEligibility;
import com.minduel.matchmaking.domain.QueueEligibility.DenialReason;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Hard-filter evaluation for queue join (KB §11.1). Order is fixed; filters are never relaxed for
 * wait time. Public denials never name peers or thresholds.
 */
@Service
public class QueueJoinEligibilityService {
    private final AccountEligibilityPort accounts;
    private final AdultPolicyEligibilityPort adultPolicies;
    private final MatchingConsentPort matchingConsent;
    private final AssessmentVectorPort assessmentVectors;
    private final ProtocolCompatibilityPort protocols;
    private final ContentBoundaryPort contentBoundaries;
    private final LiveContextPort liveContexts;
    private final JoinRateLimitPort rateLimits;
    private final CompetitionJoinabilityPort competitions;
    private final ChurnCooldownPort churnCooldowns;

    public QueueJoinEligibilityService(
            AccountEligibilityPort accounts,
            AdultPolicyEligibilityPort adultPolicies,
            MatchingConsentPort matchingConsent,
            AssessmentVectorPort assessmentVectors,
            ProtocolCompatibilityPort protocols,
            ContentBoundaryPort contentBoundaries,
            LiveContextPort liveContexts,
            JoinRateLimitPort rateLimits,
            CompetitionJoinabilityPort competitions,
            ChurnCooldownPort churnCooldowns) {
        this.accounts = Objects.requireNonNull(accounts, "accounts");
        this.adultPolicies = Objects.requireNonNull(adultPolicies, "adultPolicies");
        this.matchingConsent = Objects.requireNonNull(matchingConsent, "matchingConsent");
        this.assessmentVectors = Objects.requireNonNull(assessmentVectors, "assessmentVectors");
        this.protocols = Objects.requireNonNull(protocols, "protocols");
        this.contentBoundaries = Objects.requireNonNull(contentBoundaries, "contentBoundaries");
        this.liveContexts = Objects.requireNonNull(liveContexts, "liveContexts");
        this.rateLimits = Objects.requireNonNull(rateLimits, "rateLimits");
        this.competitions = Objects.requireNonNull(competitions, "competitions");
        this.churnCooldowns = Objects.requireNonNull(churnCooldowns, "churnCooldowns");
    }

    public record CommonChecks(
            UUID accountId,
            String language,
            String protocolVersion,
            List<String> contentBoundaries,
            boolean microphoneReady,
            Instant now) {
        public CommonChecks {
            Objects.requireNonNull(accountId, "accountId");
            Objects.requireNonNull(language, "language");
            Objects.requireNonNull(protocolVersion, "protocolVersion");
            contentBoundaries = List.copyOf(Objects.requireNonNull(contentBoundaries, "contentBoundaries"));
            Objects.requireNonNull(now, "now");
        }
    }

    /**
     * Validates live eligibility shared by random and competition joins. Does not consume rate
     * limit — call {@link #tryConsumeRateLimit(UUID)} only after all other checks pass and before
     * side effects.
     */
    public QueueEligibility evaluateLiveEligibility(CommonChecks checks) {
        Objects.requireNonNull(checks, "checks");

        if (!checks.microphoneReady()) {
            return QueueEligibility.denied(DenialReason.READINESS_REQUIRED);
        }
        if (!accounts.isActiveEligible(checks.accountId())) {
            return QueueEligibility.denied(DenialReason.ACCOUNT_NOT_ELIGIBLE);
        }
        if (!adultPolicies.hasAdultAndRequiredPolicies(checks.accountId())) {
            return QueueEligibility.denied(DenialReason.ADULT_OR_POLICY_REQUIRED);
        }
        if (!matchingConsent.hasMatchingConsent(checks.accountId())) {
            return QueueEligibility.denied(DenialReason.ADULT_OR_POLICY_REQUIRED);
        }
        Optional<Instant> cooldown = churnCooldowns.cooldownUntil(checks.accountId());
        if (cooldown.isPresent() && cooldown.get().isAfter(checks.now())) {
            return QueueEligibility.denied(DenialReason.TEMPORARILY_RESTRICTED);
        }
        if (protocols.resolveProtocolTier(checks.protocolVersion()).isEmpty()) {
            return QueueEligibility.denied(DenialReason.PROTOCOL_INCOMPATIBLE);
        }
        String language = checks.language().strip().toLowerCase(java.util.Locale.ROOT);
        if (!"en".equals(language) && !"ar".equals(language)) {
            return QueueEligibility.denied(DenialReason.LANGUAGE_MISMATCH);
        }
        if (!contentBoundaries.acceptsBoundaries(checks.accountId(), checks.contentBoundaries())) {
            return QueueEligibility.denied(DenialReason.PAIRING_UNAVAILABLE);
        }
        if (liveContexts.find(checks.accountId()).isPresent()) {
            return QueueEligibility.denied(DenialReason.LIVE_CONTEXT_CONFLICT);
        }
        if (!assessmentVectors.hasRequiredGameBatch(checks.accountId())) {
            return QueueEligibility.denied(DenialReason.ASSESSMENT_REQUIRED);
        }
        return QueueEligibility.permit();
    }

    public QueueEligibility evaluateRandom(CommonChecks checks) {
        QueueEligibility live = evaluateLiveEligibility(checks);
        if (live.denied()) {
            return live;
        }
        if (assessmentVectors.hasOwnerConfiguredAssessment()) {
            // Before full completion, matching uses queue eligibility and neutral preferences only.
            return QueueEligibility.permit();
        }
        // Ticket 2394 / assessment-policy: commercial random matching requires a
        // production-approved assessment + vector version; candidate packs never unlock queues.
        return CommercialRandomMatchingPolicy.evaluateRandomMatching(
                assessmentVectors.hasProductionApprovedAssessmentAndVectorVersion(),
                assessmentVectors.hasCompleteEligibleVector(checks.accountId()));
    }

    public QueueEligibility evaluateCompetition(CommonChecks checks, UUID competitionVersionId) {
        Objects.requireNonNull(competitionVersionId, "competitionVersionId");
        QueueEligibility live = evaluateLiveEligibility(checks);
        if (live.denied()) {
            return live;
        }
        return switch (competitions.evaluate(competitionVersionId, checks.language())) {
            case JOINABLE -> QueueEligibility.permit();
            case LANGUAGE_MISMATCH -> QueueEligibility.denied(DenialReason.LANGUAGE_MISMATCH);
            case NOT_JOINABLE -> QueueEligibility.denied(DenialReason.COMPETITION_NOT_JOINABLE);
        };
    }

    /** Consumes one join attempt; false means temporarily restricted without threshold disclosure. */
    public boolean tryConsumeRateLimit(UUID accountId) {
        return rateLimits.tryAcquireJoin(Objects.requireNonNull(accountId, "accountId"));
    }

    public String requireProtocolTier(String protocolVersion) {
        return protocols
                .resolveProtocolTier(protocolVersion)
                .orElseThrow(
                        () -> new QueueDeniedException(QueueEligibility.denied(DenialReason.PROTOCOL_INCOMPATIBLE)));
    }
}
