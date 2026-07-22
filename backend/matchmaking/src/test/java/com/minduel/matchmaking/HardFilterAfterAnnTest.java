package com.minduel.matchmaking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.matchmaking.application.CandidateHardFilter;
import com.minduel.matchmaking.application.CandidateHardFilter.FilterContext;
import com.minduel.matchmaking.application.CandidateRetrievalService;
import com.minduel.matchmaking.application.CandidateRetrievalService.RetrievalRequest;
import com.minduel.matchmaking.application.CandidateRetrievalService.RetrievalResult;
import com.minduel.matchmaking.application.CandidateRetrievalService.RetrievalStrategy;
import com.minduel.matchmaking.application.InMemoryQueuePorts.Accounts;
import com.minduel.matchmaking.application.InMemoryQueuePorts.LiveContexts;
import com.minduel.matchmaking.application.InMemoryQueuePorts.Protocols;
import com.minduel.matchmaking.application.MatchCandidate;
import com.minduel.matchmaking.application.WeightedCosineSimilarity;
import com.minduel.matchmaking.application.port.ApproximateVectorCandidatePort;
import com.minduel.matchmaking.application.port.ExactPartitionCandidatePort;
import com.minduel.matchmaking.application.port.PairExclusionPort;
import com.minduel.matchmaking.domain.QueueEligibility.DenialReason;
import com.minduel.matchmaking.domain.QueuePartition;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Hard filters re-applied after approximate HNSW shortlist (KB §11.1 / §11.5). Blocked, wrong
 * language, and boundary-incompatible candidates never survive post-ANN filtering.
 */
final class HardFilterAfterAnnTest {
    private static final Instant T0 = Instant.parse("2026-07-19T22:30:00Z");

    private Accounts accounts;
    private FakeExclusions exclusions;
    private SelectiveBoundaries boundaries;
    private LiveContexts live;
    private CandidateHardFilter hardFilter;
    private FakeAnnStore annStore;
    private CandidateRetrievalService retrieval;
    private UUID seeker;
    private QueuePartition enPartition;
    private FilterContext context;

    @BeforeEach
    void setUp() {
        accounts = new Accounts();
        exclusions = new FakeExclusions();
        boundaries = new SelectiveBoundaries();
        live = new LiveContexts();
        hardFilter = new CandidateHardFilter(accounts, exclusions, boundaries, new Protocols(), live);
        annStore = new FakeAnnStore();
        // exactScanMax=100 so partitionSize>100 selects HNSW; tests set size explicitly.
        retrieval = new CandidateRetrievalService(annStore, annStore, 100L, 50);
        seeker = UUID.randomUUID();
        enPartition = QueuePartition.random("en", "v1", "global");
        context = new FilterContext(seeker, enPartition, List.of("safe-topic"), "1");
    }

    @Test
    void blockedLanguageAndBoundaryCandidatesNeverSurviveAfterAnn() {
        // Force approximate path: partition size > exact scan max (100).
        annStore.partitionSize = 500;

        UUID ok = UUID.randomUUID();
        UUID blocked = UUID.randomUUID();
        UUID wrongLanguage = UUID.randomUUID();
        UUID boundaryBad = UUID.randomUUID();

        QueuePartition arPartition = QueuePartition.random("ar", "v1", "global");

        List<MatchCandidate> shortlist = List.of(
                candidate(ok, enPartition),
                candidate(blocked, enPartition),
                candidate(wrongLanguage, arPartition),
                candidate(boundaryBad, enPartition));
        annStore.shortlist = shortlist;

        for (UUID id : List.of(ok, blocked, wrongLanguage, boundaryBad)) {
            accounts.active.add(id);
            live.tryClaimQueue(id, UUID.randomUUID());
        }
        exclusions.blocked.add(pairKey(seeker, blocked));
        // Boundary rejection only for boundaryBad account.
        boundaries.acceptAll = true;
        boundaries.rejectAccounts.add(boundaryBad);

        RetrievalResult ann = retrieval.retrieve(new RetrievalRequest(
                enPartition, seeker, unitVector()));
        assertEquals(RetrievalStrategy.APPROXIMATE_HNSW_THEN_EXACT_RERANK, ann.strategy());
        assertEquals(4, ann.candidates().size());

        List<MatchCandidate> survivors = hardFilter.filterAll(context, ann.candidates());
        assertEquals(List.of(ok), survivors.stream().map(MatchCandidate::accountId).toList());

        assertEquals(
                DenialReason.PAIRING_UNAVAILABLE,
                hardFilter.evaluate(context, candidate(blocked, enPartition)).reason().orElseThrow());
        assertEquals(
                DenialReason.LANGUAGE_MISMATCH,
                hardFilter
                        .evaluate(context, candidate(wrongLanguage, arPartition))
                        .reason()
                        .orElseThrow());
        assertEquals(
                DenialReason.PAIRING_UNAVAILABLE,
                hardFilter
                        .evaluate(context, candidate(boundaryBad, enPartition))
                        .reason()
                        .orElseThrow());
    }

    @Test
    void annHighSimilarityDoesNotBypassHardFilters() {
        annStore.partitionSize = 500;
        UUID toxic = UUID.randomUUID();
        accounts.active.add(toxic);
        live.tryClaimQueue(toxic, UUID.randomUUID());
        exclusions.severe.add(pairKey(seeker, toxic));
        annStore.shortlist = List.of(candidate(toxic, enPartition));

        RetrievalResult ann =
                retrieval.retrieve(new RetrievalRequest(enPartition, seeker, unitVector()));
        assertFalse(ann.candidates().isEmpty());

        List<MatchCandidate> after = hardFilter.filterAll(context, ann.candidates());
        assertTrue(after.isEmpty());
        // Public denial never names the peer.
        String msg = hardFilter
                .evaluate(context, candidate(toxic, enPartition))
                .publicMessage();
        assertFalse(msg.contains(toxic.toString()));
    }

    @Test
    void exactPathAlsoAppliesHardFiltersBeforePairing() {
        // Below threshold uses exact scan; filters still apply.
        annStore.partitionSize = 50;
        UUID ok = UUID.randomUUID();
        UUID blocked = UUID.randomUUID();
        accounts.active.add(ok);
        accounts.active.add(blocked);
        live.tryClaimQueue(ok, UUID.randomUUID());
        live.tryClaimQueue(blocked, UUID.randomUUID());
        exclusions.blocked.add(pairKey(seeker, blocked));
        annStore.exactMembers = List.of(candidate(ok, enPartition), candidate(blocked, enPartition));

        RetrievalResult exact =
                retrieval.retrieve(new RetrievalRequest(enPartition, seeker, null));
        assertEquals(RetrievalStrategy.EXACT_SCAN, exact.strategy());
        List<MatchCandidate> survivors = hardFilter.filterAll(context, exact.candidates());
        assertEquals(1, survivors.size());
        assertEquals(ok, survivors.get(0).accountId());
    }

    private MatchCandidate candidate(UUID id, QueuePartition partition) {
        return new MatchCandidate(
                id,
                partition,
                T0,
                Duration.ofSeconds(30),
                BigDecimal.ONE,
                0,
                partition.protocolTier(),
                partition.competitionVersionId());
    }

    private static BigDecimal[] unitVector() {
        BigDecimal[] v = new BigDecimal[WeightedCosineSimilarity.DIMENSION_COUNT];
        Arrays.fill(v, BigDecimal.ONE);
        return v;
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

    /** Boundaries that can reject specific accounts. */
    private static final class SelectiveBoundaries
            extends com.minduel.matchmaking.application.InMemoryQueuePorts.Boundaries {
        final Set<UUID> rejectAccounts = new HashSet<>();

        @Override
        public boolean acceptsBoundaries(UUID accountId, List<String> contentBoundaries) {
            if (rejectAccounts.contains(accountId)) {
                return false;
            }
            return super.acceptsBoundaries(accountId, contentBoundaries);
        }
    }

    private static final class FakeAnnStore
            implements ExactPartitionCandidatePort, ApproximateVectorCandidatePort {
        long partitionSize;
        List<MatchCandidate> shortlist = List.of();
        List<MatchCandidate> exactMembers = List.of();

        @Override
        public List<MatchCandidate> listEligibleInPartition(
                QueuePartition partition, UUID seekerAccountId) {
            return exactMembers.stream()
                    .filter(c -> !c.accountId().equals(seekerAccountId))
                    .toList();
        }

        @Override
        public long partitionSize(QueuePartition partition) {
            return partitionSize;
        }

        @Override
        public List<MatchCandidate> approximateTopK(
                QueuePartition partition,
                UUID seekerAccountId,
                BigDecimal[] seekerVector,
                int limit) {
            return new ArrayList<>(shortlist);
        }
    }
}
