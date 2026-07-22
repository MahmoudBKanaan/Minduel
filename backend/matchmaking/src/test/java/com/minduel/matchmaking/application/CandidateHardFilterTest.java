package com.minduel.matchmaking.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.matchmaking.application.CandidateHardFilter.FilterContext;
import com.minduel.matchmaking.application.InMemoryQueuePorts.Accounts;
import com.minduel.matchmaking.application.InMemoryQueuePorts.Boundaries;
import com.minduel.matchmaking.application.InMemoryQueuePorts.LiveContexts;
import com.minduel.matchmaking.application.InMemoryQueuePorts.Protocols;
import com.minduel.matchmaking.application.port.LiveContextPort;
import com.minduel.matchmaking.application.port.PairExclusionPort;
import com.minduel.matchmaking.domain.QueueEligibility.DenialReason;
import com.minduel.matchmaking.domain.QueuePartition;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

final class CandidateHardFilterTest {
    private Accounts accounts;
    private FakeExclusions exclusions;
    private Boundaries boundaries;
    private LiveContexts live;
    private CandidateHardFilter filter;
    private UUID seeker;
    private UUID candidateId;
    private QueuePartition enPartition;
    private FilterContext context;

    @BeforeEach
    void setUp() {
        accounts = new Accounts();
        exclusions = new FakeExclusions();
        boundaries = new Boundaries();
        live = new LiveContexts();
        filter = new CandidateHardFilter(accounts, exclusions, boundaries, new Protocols(), live);
        seeker = UUID.randomUUID();
        candidateId = UUID.randomUUID();
        enPartition = QueuePartition.random("en", "v1", "global");
        accounts.active.add(candidateId);
        live.tryClaimQueue(candidateId, UUID.randomUUID());
        context = new FilterContext(seeker, enPartition, List.of(), "1");
    }

    @Test
    void allowsCompatibleCandidate() {
        assertTrue(filter.evaluate(context, candidate(candidateId, enPartition)).allowed());
    }

    @Test
    void deniesLanguageMismatch() {
        QueuePartition ar = QueuePartition.random("ar", "v1", "global");
        var outcome = filter.evaluate(context, candidate(candidateId, ar));
        assertEquals(DenialReason.LANGUAGE_MISMATCH, outcome.reason().orElseThrow());
    }

    @Test
    void deniesBlockWithoutNamingPeer() {
        exclusions.blocked.add(pairKey(seeker, candidateId));
        var outcome = filter.evaluate(context, candidate(candidateId, enPartition));
        assertEquals(DenialReason.PAIRING_UNAVAILABLE, outcome.reason().orElseThrow());
        assertTrue(outcome.publicMessage().toLowerCase().contains("matching")
                || outcome.publicReasonCode().equals("PAIRING_UNAVAILABLE"));
        assertTrue(!outcome.publicMessage().contains(candidateId.toString()));
    }

    @Test
    void deniesSeverePairExclusion() {
        exclusions.severe.add(pairKey(seeker, candidateId));
        assertEquals(
                DenialReason.PAIRING_UNAVAILABLE,
                filter.evaluate(context, candidate(candidateId, enPartition))
                        .reason()
                        .orElseThrow());
    }

    @Test
    void deniesInactiveAccount() {
        accounts.active.remove(candidateId);
        assertEquals(
                DenialReason.ACCOUNT_NOT_ELIGIBLE,
                filter.evaluate(context, candidate(candidateId, enPartition))
                        .reason()
                        .orElseThrow());
    }

    @Test
    void deniesIncompatibleContentBoundaries() {
        boundaries.acceptAll = false;
        assertEquals(
                DenialReason.PAIRING_UNAVAILABLE,
                filter.evaluate(context, candidate(candidateId, enPartition))
                        .reason()
                        .orElseThrow());
    }

    @Test
    void deniesProtocolMismatch() {
        MatchCandidate c = new MatchCandidate(
                candidateId,
                enPartition,
                Instant.parse("2026-07-19T20:00:00Z"),
                Duration.ofSeconds(10),
                BigDecimal.ONE,
                0,
                "webrtc-v1",
                null);
        assertEquals(
                DenialReason.PROTOCOL_INCOMPATIBLE,
                filter.evaluate(context, c).reason().orElseThrow());
    }

    @Test
    void deniesLiveBattleContext() {
        live.put(candidateId, new LiveContextPort.LiveContext(LiveContextPort.Kind.BATTLE, UUID.randomUUID()));
        assertEquals(
                DenialReason.LIVE_CONTEXT_CONFLICT,
                filter.evaluate(context, candidate(candidateId, enPartition))
                        .reason()
                        .orElseThrow());
    }

    @Test
    void deniesCompetitionVersionMismatch() {
        UUID v1 = UUID.randomUUID();
        UUID v2 = UUID.randomUUID();
        QueuePartition seekerComp = QueuePartition.competition("en", v1, "v1", "global");
        QueuePartition candComp = QueuePartition.competition("en", v2, "v1", "global");
        FilterContext competitionContext = new FilterContext(seeker, seekerComp, List.of(), "1");
        MatchCandidate c = new MatchCandidate(
                candidateId,
                candComp,
                Instant.parse("2026-07-19T20:00:00Z"),
                Duration.ofSeconds(10),
                BigDecimal.ONE,
                0,
                "v1",
                v2);
        assertEquals(
                DenialReason.COMPETITION_NOT_JOINABLE,
                filter.evaluate(competitionContext, c).reason().orElseThrow());
    }

    @Test
    void filterAllPreservesOrderOfSurvivors() {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        UUID c = UUID.randomUUID();
        accounts.active.add(a);
        accounts.active.add(b);
        accounts.active.add(c);
        live.tryClaimQueue(a, UUID.randomUUID());
        live.tryClaimQueue(b, UUID.randomUUID());
        live.tryClaimQueue(c, UUID.randomUUID());
        exclusions.blocked.add(pairKey(seeker, b));
        List<MatchCandidate> input =
                List.of(candidate(a, enPartition), candidate(b, enPartition), candidate(c, enPartition));
        List<MatchCandidate> kept = filter.filterAll(context, input);
        assertEquals(List.of(a, c), kept.stream().map(MatchCandidate::accountId).toList());
    }

    private MatchCandidate candidate(UUID id, QueuePartition partition) {
        return new MatchCandidate(
                id,
                partition,
                Instant.parse("2026-07-19T20:00:00Z"),
                Duration.ofSeconds(30),
                BigDecimal.ONE,
                0,
                partition.protocolTier(),
                partition.competitionVersionId());
    }

    private static String pairKey(UUID a, UUID b) {
        return a.compareTo(b) < 0 ? a + ":" + b : b + ":" + a;
    }

    private static final class FakeExclusions implements PairExclusionPort {
        final Set<String> blocked = new HashSet<>();
        final Set<String> severe = new HashSet<>();

        @Override
        public boolean isBlocked(UUID accountA, UUID accountB) {
            return blocked.contains(pairKey(accountA, accountB));
        }

        @Override
        public boolean isSeverePairExcluded(UUID accountA, UUID accountB) {
            return severe.contains(pairKey(accountA, accountB));
        }
    }
}
