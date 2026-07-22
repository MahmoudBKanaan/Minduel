package com.minduel.matchmaking.application;

import com.minduel.matchmaking.application.port.AccountEligibilityPort;
import com.minduel.matchmaking.application.port.ContentBoundaryPort;
import com.minduel.matchmaking.application.port.LiveContextPort;
import com.minduel.matchmaking.application.port.LiveContextPort.Kind;
import com.minduel.matchmaking.application.port.PairExclusionPort;
import com.minduel.matchmaking.application.port.ProtocolCompatibilityPort;
import com.minduel.matchmaking.domain.QueueEligibility;
import com.minduel.matchmaking.domain.QueueEligibility.DenialReason;
import com.minduel.matchmaking.domain.QueueMode;
import com.minduel.matchmaking.domain.QueuePartition;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Post-retrieval hard-filter revalidation (KB §11.1 / §11.5 / §11.6 step 1).
 *
 * <p>Reapplies language isolation, block graph, severe pair exclusions, account status, content
 * boundaries, protocol compatibility, one-live-context (BR-001) and exact competition version after
 * candidate retrieval — including after approximate HNSW shortlists. Hard filters are never relaxed
 * for wait time. Public denials never name the other participant.
 */
@Service
public class CandidateHardFilter {
    private final AccountEligibilityPort accounts;
    private final PairExclusionPort pairExclusions;
    private final ContentBoundaryPort contentBoundaries;
    private final ProtocolCompatibilityPort protocols;
    private final LiveContextPort liveContexts;

    public CandidateHardFilter(
            AccountEligibilityPort accounts,
            PairExclusionPort pairExclusions,
            ContentBoundaryPort contentBoundaries,
            ProtocolCompatibilityPort protocols,
            LiveContextPort liveContexts) {
        this.accounts = Objects.requireNonNull(accounts, "accounts");
        this.pairExclusions = Objects.requireNonNull(pairExclusions, "pairExclusions");
        this.contentBoundaries = Objects.requireNonNull(contentBoundaries, "contentBoundaries");
        this.protocols = Objects.requireNonNull(protocols, "protocols");
        this.liveContexts = Objects.requireNonNull(liveContexts, "liveContexts");
    }

    public record FilterContext(
            UUID seekerAccountId,
            QueuePartition seekerPartition,
            List<String> seekerContentBoundaries,
            String seekerProtocolVersion) {
        public FilterContext {
            Objects.requireNonNull(seekerAccountId, "seekerAccountId");
            Objects.requireNonNull(seekerPartition, "seekerPartition");
            seekerContentBoundaries =
                    List.copyOf(Objects.requireNonNull(seekerContentBoundaries, "seekerContentBoundaries"));
            Objects.requireNonNull(seekerProtocolVersion, "seekerProtocolVersion");
        }
    }

    /**
     * Evaluates whether {@code candidate} may be paired with the seeker. Does not disclose which
     * peer rule failed beyond a public {@link QueueEligibility} code.
     */
    public QueueEligibility evaluate(FilterContext context, MatchCandidate candidate) {
        Objects.requireNonNull(context, "context");
        Objects.requireNonNull(candidate, "candidate");

        if (context.seekerAccountId().equals(candidate.accountId())) {
            return QueueEligibility.denied(DenialReason.NOT_ALLOWED);
        }

        // Language isolation (EN/AR never mixed).
        if (!context.seekerPartition().sameLanguage(candidate.partition().language())) {
            return QueueEligibility.denied(DenialReason.LANGUAGE_MISMATCH);
        }
        if (!context.seekerPartition().language().equals(candidate.partition().language())) {
            return QueueEligibility.denied(DenialReason.LANGUAGE_MISMATCH);
        }

        // Mode / exact competition version.
        if (context.seekerPartition().mode() != candidate.partition().mode()) {
            return QueueEligibility.denied(DenialReason.NOT_ALLOWED);
        }
        if (context.seekerPartition().mode() == QueueMode.COMPETITION) {
            UUID seekerComp = context.seekerPartition().competitionVersionId();
            UUID candComp = candidate.competitionVersionId() != null
                    ? candidate.competitionVersionId()
                    : candidate.partition().competitionVersionId();
            if (seekerComp == null || candComp == null || !seekerComp.equals(candComp)) {
                return QueueEligibility.denied(DenialReason.COMPETITION_NOT_JOINABLE);
            }
        }

        // Protocol tier compatibility for both sides.
        if (protocols.resolveProtocolTier(context.seekerProtocolVersion()).isEmpty()) {
            return QueueEligibility.denied(DenialReason.PROTOCOL_INCOMPATIBLE);
        }
        String candidateTier = candidate.protocolTier() != null
                ? candidate.protocolTier()
                : candidate.partition().protocolTier();
        if (!context.seekerPartition().protocolTier().equals(candidateTier)) {
            return QueueEligibility.denied(DenialReason.PROTOCOL_INCOMPATIBLE);
        }

        // Account status for candidate (seeker already joined under own checks).
        if (!accounts.isActiveEligible(candidate.accountId())) {
            return QueueEligibility.denied(DenialReason.ACCOUNT_NOT_ELIGIBLE);
        }

        // Blocks and severe pair exclusions — vague pairing denial only.
        if (pairExclusions.isBlocked(context.seekerAccountId(), candidate.accountId())
                || pairExclusions.isSeverePairExcluded(
                        context.seekerAccountId(), candidate.accountId())) {
            return QueueEligibility.denied(DenialReason.PAIRING_UNAVAILABLE);
        }

        // Content boundaries (seeker settings applied; pair-level compatibility).
        if (!contentBoundaries.acceptsBoundaries(
                candidate.accountId(), context.seekerContentBoundaries())) {
            return QueueEligibility.denied(DenialReason.PAIRING_UNAVAILABLE);
        }

        // Live context: candidate must still be QUEUE-eligible (not reserved/battling elsewhere).
        var live = liveContexts.find(candidate.accountId());
        if (live.isPresent()) {
            Kind kind = live.get().kind();
            if (kind == Kind.RESERVATION || kind == Kind.BATTLE) {
                return QueueEligibility.denied(DenialReason.LIVE_CONTEXT_CONFLICT);
            }
        }

        return QueueEligibility.allowed();
    }

    /** Filters a retrieval shortlist; order preserved. */
    public List<MatchCandidate> filterAll(FilterContext context, List<MatchCandidate> candidates) {
        Objects.requireNonNull(context, "context");
        Objects.requireNonNull(candidates, "candidates");
        List<MatchCandidate> kept = new ArrayList<>();
        for (MatchCandidate candidate : candidates) {
            if (evaluate(context, candidate).allowed()) {
                kept.add(candidate);
            }
        }
        return List.copyOf(kept);
    }
}
