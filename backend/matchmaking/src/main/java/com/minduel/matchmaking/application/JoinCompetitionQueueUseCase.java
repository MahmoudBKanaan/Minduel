package com.minduel.matchmaking.application;

import com.minduel.matchmaking.application.port.LiveContextPort;
import com.minduel.matchmaking.application.port.QueueMembershipPort;
import com.minduel.matchmaking.application.port.RegionGroupPort;
import com.minduel.matchmaking.application.port.SessionValidationPort;
import com.minduel.matchmaking.domain.QueueEligibility;
import com.minduel.matchmaking.domain.QueueEligibility.DenialReason;
import com.minduel.matchmaking.domain.QueuePartition;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Joins the exact language-and-competition-version queue (KB §8.3 / §11.1).
 *
 * <p>Validates all live eligibility hard filters plus an active exact competition version that is
 * joinable in the requested language.
 */
@Service
public class JoinCompetitionQueueUseCase {
    private final QueueJoinEligibilityService eligibility;
    private final QueueMembershipPort memberships;
    private final LiveContextPort liveContexts;
    private final RegionGroupPort regionGroups;
    private final SessionValidationPort sessions;
    private final Clock clock;

    public JoinCompetitionQueueUseCase(
            QueueJoinEligibilityService eligibility,
            QueueMembershipPort memberships,
            LiveContextPort liveContexts,
            RegionGroupPort regionGroups,
            SessionValidationPort sessions,
            Clock clock) {
        this.eligibility = Objects.requireNonNull(eligibility, "eligibility");
        this.memberships = Objects.requireNonNull(memberships, "memberships");
        this.liveContexts = Objects.requireNonNull(liveContexts, "liveContexts");
        this.regionGroups = Objects.requireNonNull(regionGroups, "regionGroups");
        this.sessions = Objects.requireNonNull(sessions, "sessions");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /**
     * Enforces owner eligibility, exact active/joinable competition version and language, one
     * active queue, readiness, protocol compatibility and principal-scoped idempotent replay.
     */
    public JoinQueueResult join(JoinCompetitionQueueCommand command, ActorContext actor) {
        if (command == null || actor == null || actor.correlationId() == null) {
            throw new IllegalArgumentException("Queue command and actor context are required");
        }
        if (actor.accountId().isEmpty()) {
            throw new AuthenticationFailureException();
        }
        JoinQueueResult result = joinEligibleOwnerToExactVersion(command, actor);
        if (result == null
                || result.queueMembershipId() == null
                || result.joinedAt() == null
                || result.partition() == null
                || result.partition().isBlank()) {
            throw new StateConflictException();
        }
        return result;
    }

    public JoinQueueResult joinEligibleOwnerToExactVersion(
            JoinCompetitionQueueCommand command, ActorContext actor) {
        Objects.requireNonNull(command, "command");
        Objects.requireNonNull(actor, "actor");
        UUID accountId = actor.accountId().orElseThrow(AuthenticationFailureException::new);
        Instant now = clock.instant();

        Optional<QueueMembership> prior =
                memberships.findByIdempotency(accountId, command.idempotencyKey());
        if (prior.isPresent()) {
            Optional<QueueMembership> current = memberships.findByAccount(accountId);
            if (current.isPresent()
                    && current.get().membershipId().equals(prior.get().membershipId())) {
                return toResult(current.get());
            }
        }

        // Competition join does not carry client content-boundary list; empty list still exercises
        // the boundary port (profile defaults apply server-side).
        QueueJoinEligibilityService.CommonChecks checks =
                new QueueJoinEligibilityService.CommonChecks(
                        accountId,
                        command.language().name(),
                        command.protocolVersion(),
                        List.of(),
                        command.microphoneReady(),
                        now);

        QueueEligibility outcome =
                eligibility.evaluateCompetition(checks, command.competitionVersionId());
        if (outcome.denied()) {
            throw denial(outcome);
        }

        if (!eligibility.tryConsumeRateLimit(accountId)) {
            throw denial(QueueEligibility.denied(DenialReason.TEMPORARILY_RESTRICTED));
        }

        String protocolTier = eligibility.requireProtocolTier(command.protocolVersion());
        String region = regionGroups.resolveRegionGroup(accountId, command.networkClass().name());
        QueuePartition partition = QueuePartition.competition(
                command.language().name(),
                command.competitionVersionId(),
                protocolTier,
                region);

        UUID membershipId = UUID.randomUUID();
        UUID sessionId = sessions.activeSessionId(accountId).orElse(null);

        if (!liveContexts.tryClaimQueue(accountId, membershipId)) {
            throw denial(QueueEligibility.denied(DenialReason.LIVE_CONTEXT_CONFLICT));
        }

        try {
            QueueMembership membership = memberships.enqueue(
                    membershipId, accountId, partition, now, command.idempotencyKey(), sessionId);
            return toResult(membership);
        } catch (RuntimeException ex) {
            liveContexts.clearQueue(accountId, membershipId);
            throw ex;
        }
    }

    private static JoinQueueResult toResult(QueueMembership membership) {
        return new JoinQueueResult(
                membership.membershipId(),
                OffsetDateTime.ofInstant(membership.joinedAt(), ZoneOffset.UTC),
                membership.partition().key());
    }

    private static RuntimeException denial(QueueEligibility outcome) {
        if (outcome.reason().orElse(null) == DenialReason.LIVE_CONTEXT_CONFLICT) {
            return new StateConflictException();
        }
        return new QueueDeniedException(outcome);
    }
}
