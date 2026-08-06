package com.minduel.matchmaking.application;

import com.minduel.matchmaking.application.port.AccountEligibilityPort;
import com.minduel.matchmaking.application.port.AdultPolicyEligibilityPort;
import com.minduel.matchmaking.application.port.AssessmentVectorPort;
import com.minduel.matchmaking.application.port.CancelIdempotencyPort;
import com.minduel.matchmaking.application.port.ChurnCooldownPort;
import com.minduel.matchmaking.application.port.CompetitionJoinabilityPort;
import com.minduel.matchmaking.application.port.ContentBoundaryPort;
import com.minduel.matchmaking.application.port.JoinRateLimitPort;
import com.minduel.matchmaking.application.port.LiveContextPort;
import com.minduel.matchmaking.application.port.MatchingConsentPort;
import com.minduel.matchmaking.application.port.PresencePort;
import com.minduel.matchmaking.application.port.ProtocolCompatibilityPort;
import com.minduel.matchmaking.application.port.QueueMembershipPort;
import com.minduel.matchmaking.application.port.RegionGroupPort;
import com.minduel.matchmaking.application.port.SessionValidationPort;
import com.minduel.matchmaking.domain.QueuePartition;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** In-memory fakes for matchmaking application and integration tests. */
public final class InMemoryQueuePorts {
    private InMemoryQueuePorts() {}

    public static final class Accounts implements AccountEligibilityPort {
        public final Set<UUID> active = ConcurrentHashMap.newKeySet();

        @Override
        public boolean isActiveEligible(UUID accountId) {
            return active.contains(accountId);
        }
    }

    public static final class AdultPolicies implements AdultPolicyEligibilityPort {
        public final Set<UUID> eligible = ConcurrentHashMap.newKeySet();

        @Override
        public boolean hasAdultAndRequiredPolicies(UUID accountId) {
            return eligible.contains(accountId);
        }
    }

    public static final class MatchingConsent implements MatchingConsentPort {
        public final Set<UUID> consented = ConcurrentHashMap.newKeySet();

        @Override
        public boolean hasMatchingConsent(UUID accountId) {
            return consented.contains(accountId);
        }
    }

    public static final class AssessmentVectors implements AssessmentVectorPort {
        public final Set<UUID> complete = ConcurrentHashMap.newKeySet();
        /**
         * Test default true so existing join suites exercise personal-vector gates. Set false to
         * assert commercial production-approval blocking (ticket 2394).
         */
        public boolean productionApprovedAssessmentAndVector = true;

        @Override
        public boolean hasCompleteEligibleVector(UUID accountId) {
            return complete.contains(accountId);
        }

        @Override
        public boolean hasProductionApprovedAssessmentAndVectorVersion() {
            return productionApprovedAssessmentAndVector;
        }
    }

    public static final class Protocols implements ProtocolCompatibilityPort {
        @Override
        public Optional<String> resolveProtocolTier(String protocolVersion) {
            if (protocolVersion == null || protocolVersion.isBlank()) {
                return Optional.empty();
            }
            String v = protocolVersion.strip();
            if ("1".equals(v) || "v1".equalsIgnoreCase(v)) {
                return Optional.of("v1");
            }
            if ("webrtc-v1".equalsIgnoreCase(v)) {
                return Optional.of("webrtc-v1");
            }
            return Optional.empty();
        }
    }

    public static class Boundaries implements ContentBoundaryPort {
        public boolean acceptAll = true;

        @Override
        public boolean acceptsBoundaries(UUID accountId, List<String> contentBoundaries) {
            return acceptAll;
        }
    }

    public static final class LiveContexts implements LiveContextPort {
        private final Map<UUID, LiveContext> byAccount = new ConcurrentHashMap<>();

        @Override
        public Optional<LiveContext> find(UUID accountId) {
            return Optional.ofNullable(byAccount.get(accountId));
        }

        @Override
        public boolean tryClaimQueue(UUID accountId, UUID membershipId) {
            LiveContext existing = byAccount.get(accountId);
            if (existing != null) {
                return false;
            }
            byAccount.put(accountId, new LiveContext(Kind.QUEUE, membershipId));
            return true;
        }

        @Override
        public void clearQueue(UUID accountId, UUID membershipId) {
            LiveContext existing = byAccount.get(accountId);
            if (existing != null
                    && existing.kind() == Kind.QUEUE
                    && existing.relatedId().equals(membershipId)) {
                byAccount.remove(accountId);
            }
        }

        @Override
        public void clearIfQueue(UUID accountId) {
            LiveContext existing = byAccount.get(accountId);
            if (existing != null && existing.kind() == Kind.QUEUE) {
                byAccount.remove(accountId);
            }
        }

        @Override
        public boolean tryClaimReservation(UUID accountId, UUID matchId) {
            LiveContext existing = byAccount.get(accountId);
            if (existing != null) {
                return existing.kind() == Kind.RESERVATION
                        && existing.relatedId().equals(matchId);
            }
            byAccount.put(accountId, new LiveContext(Kind.RESERVATION, matchId));
            return true;
        }

        @Override
        public void clearReservation(UUID accountId, UUID matchId) {
            LiveContext existing = byAccount.get(accountId);
            if (existing != null
                    && existing.kind() == Kind.RESERVATION
                    && existing.relatedId().equals(matchId)) {
                byAccount.remove(accountId);
            }
        }

        public void put(UUID accountId, LiveContext context) {
            byAccount.put(accountId, context);
        }
    }

    public static final class Memberships implements QueueMembershipPort {
        private final Map<UUID, QueueMembership> byAccount = new ConcurrentHashMap<>();
        private final Map<String, QueueMembership> byIdempotency = new ConcurrentHashMap<>();

        @Override
        public Optional<QueueMembership> findByAccount(UUID accountId) {
            return Optional.ofNullable(byAccount.get(accountId));
        }

        @Override
        public Optional<QueueMembership> findByIdempotency(UUID accountId, String idempotencyKey) {
            return Optional.ofNullable(byIdempotency.get(accountId + ":" + idempotencyKey));
        }

        @Override
        public QueueMembership enqueue(
                UUID membershipId,
                UUID accountId,
                QueuePartition partition,
                Instant joinedAt,
                String idempotencyKey,
                UUID sessionId) {
            QueueMembership membership = new QueueMembership(
                    membershipId, accountId, partition, joinedAt, joinedAt, idempotencyKey, sessionId);
            byAccount.put(accountId, membership);
            byIdempotency.put(accountId + ":" + idempotencyKey, membership);
            return membership;
        }

        @Override
        public Optional<QueueMembership> removeByAccount(UUID accountId) {
            return Optional.ofNullable(byAccount.remove(accountId));
        }

        @Override
        public boolean refreshTtl(UUID accountId, UUID expectedMembershipId, Instant heartbeatAt) {
            QueueMembership current = byAccount.get(accountId);
            if (current == null || !current.membershipId().equals(expectedMembershipId)) {
                return false;
            }
            byAccount.put(accountId, current.withHeartbeat(heartbeatAt));
            return true;
        }
    }

    public static final class RateLimits implements JoinRateLimitPort {
        public boolean admit = true;

        @Override
        public boolean tryAcquireJoin(UUID accountId) {
            return admit;
        }
    }

    public static final class Churn implements ChurnCooldownPort {
        private final Map<UUID, Instant> until = new ConcurrentHashMap<>();
        public Duration cancelCooldown = Duration.ofSeconds(30);

        @Override
        public Instant applyCancelCooldown(UUID accountId, Instant now) {
            Instant end = now.plus(cancelCooldown);
            until.put(accountId, end);
            return end;
        }

        @Override
        public Optional<Instant> cooldownUntil(UUID accountId) {
            return Optional.ofNullable(until.get(accountId));
        }
    }

    public static final class Competitions implements CompetitionJoinabilityPort {
        public Outcome defaultOutcome = Outcome.JOINABLE;
        public final Map<UUID, Outcome> byId = new ConcurrentHashMap<>();

        @Override
        public Outcome evaluate(UUID competitionVersionId, String language) {
            return byId.getOrDefault(competitionVersionId, defaultOutcome);
        }
    }

    public static final class Regions implements RegionGroupPort {
        @Override
        public String resolveRegionGroup(UUID accountId, String networkClass) {
            return "global";
        }
    }

    public static final class Sessions implements SessionValidationPort {
        public final Map<UUID, UUID> active = new ConcurrentHashMap<>();

        @Override
        public Optional<UUID> activeSessionId(UUID accountId) {
            return Optional.ofNullable(active.get(accountId));
        }
    }

    public static final class Presence implements PresencePort {
        public boolean refreshOk = true;
        public int refreshCount;

        @Override
        public boolean refreshPresence(UUID accountId, UUID sessionId, Instant now) {
            if (!refreshOk) {
                return false;
            }
            refreshCount++;
            return true;
        }
    }

    public static final class CancelIdempotency implements CancelIdempotencyPort {
        private final Map<String, CancelQueueResult> store = new ConcurrentHashMap<>();

        @Override
        public Optional<CancelQueueResult> find(UUID accountId, String idempotencyKey) {
            return Optional.ofNullable(store.get(accountId + ":" + idempotencyKey));
        }

        @Override
        public void save(UUID accountId, String idempotencyKey, CancelQueueResult result) {
            store.put(accountId + ":" + idempotencyKey, result);
        }
    }

    public static QueueJoinEligibilityService eligibility(
            Accounts accounts,
            AdultPolicies adult,
            MatchingConsent consent,
            AssessmentVectors vectors,
            Protocols protocols,
            Boundaries boundaries,
            LiveContexts live,
            RateLimits rate,
            Competitions competitions,
            Churn churn) {
        return new QueueJoinEligibilityService(
                accounts, adult, consent, vectors, protocols, boundaries, live, rate, competitions, churn);
    }
}
