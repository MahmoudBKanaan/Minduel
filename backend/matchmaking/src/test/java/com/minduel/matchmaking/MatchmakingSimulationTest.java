package com.minduel.matchmaking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.matchmaking.application.CandidateHardFilter;
import com.minduel.matchmaking.application.CandidateHardFilter.FilterContext;
import com.minduel.matchmaking.application.CandidateRetrievalService;
import com.minduel.matchmaking.application.CandidateRetrievalService.RetrievalRequest;
import com.minduel.matchmaking.application.CandidateRetrievalService.RetrievalStrategy;
import com.minduel.matchmaking.application.CandidateTieBreaker;
import com.minduel.matchmaking.application.InMemoryQueuePorts.Accounts;
import com.minduel.matchmaking.application.InMemoryQueuePorts.Boundaries;
import com.minduel.matchmaking.application.InMemoryQueuePorts.LiveContexts;
import com.minduel.matchmaking.application.InMemoryQueuePorts.Protocols;
import com.minduel.matchmaking.application.MatchCandidate;
import com.minduel.matchmaking.application.NetworkSuitability.MediaViability;
import com.minduel.matchmaking.application.PairScoreCalculator;
import com.minduel.matchmaking.application.PairScoreCalculator.ScoreInput;
import com.minduel.matchmaking.application.PairScoreCalculator.ScoreResult;
import com.minduel.matchmaking.application.WaitingFairnessBonus;
import com.minduel.matchmaking.application.WeightedCosineSimilarity;
import com.minduel.matchmaking.application.port.ApproximateVectorCandidatePort;
import com.minduel.matchmaking.application.port.ExactPartitionCandidatePort;
import com.minduel.matchmaking.application.port.PairExclusionPort;
import com.minduel.matchmaking.config.CompatibilityThresholdConfiguration;
import com.minduel.matchmaking.domain.QueuePartition;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Offline matchmaking simulation (KB §11.4–§11.5): starvation risk, liquidity, soft threshold
 * relaxation, waiting fairness, and approximate-retrieval recall against exact ranking.
 */
final class MatchmakingSimulationTest {
    private static final Instant T0 = Instant.parse("2026-07-20T00:00:00Z");
    private static final int POPULATION = 200;

    private SimulationWorld world;
    private CandidateRetrievalService retrieval;
    private CandidateHardFilter hardFilter;
    private PairScoreCalculator scores;
    private CandidateTieBreaker ties;
    private CompatibilityThresholdConfiguration thresholds;
    private QueuePartition partition;

    @BeforeEach
    void setUp() {
        world = new SimulationWorld();
        retrieval = new CandidateRetrievalService(world, world, 10_000L, 100);
        hardFilter = new CandidateHardFilter(
                world.accounts, world.exclusions, world.boundaries, new Protocols(), world.live);
        scores = new PairScoreCalculator();
        ties = new CandidateTieBreaker();
        thresholds = CompatibilityThresholdConfiguration.initialDefaults();
        partition = QueuePartition.random("en", "v1", "global");
        world.seedPopulation(partition, POPULATION);
    }

    @Test
    void longWaitersReceiveHigherFairnessBonusAndLowerSoftThreshold() {
        Duration shortWait = Duration.ofSeconds(30);
        Duration longWait = Duration.ofSeconds(200);
        BigDecimal shortBonus = WaitingFairnessBonus.bonusForWait(shortWait);
        BigDecimal longBonus = WaitingFairnessBonus.bonusForWait(longWait);
        assertTrue(longBonus.compareTo(shortBonus) > 0);

        assertEquals(0, thresholds.minimumPairScoreForWaitSeconds(30).compareTo(new BigDecimal("0.62")));
        assertEquals(0, thresholds.minimumPairScoreForWaitSeconds(200).compareTo(new BigDecimal("0.48")));

        // Soft relaxation never disables hard filters: a blocked peer still fails hard filter.
        UUID seeker = world.accountsList.get(0);
        UUID blocked = world.accountsList.get(1);
        world.exclusions.blocked.add(pairKey(seeker, blocked));
        FilterContext ctx = new FilterContext(seeker, partition, List.of(), "1");
        assertTrue(hardFilter.evaluate(ctx, world.asCandidate(blocked, longWait)).denied());
    }

    @Test
    void liquidityExactScanFindsPartnersForMostSeekers() {
        int matched = 0;
        Set<UUID> used = new HashSet<>();
        for (UUID seeker : world.accountsList) {
            if (used.contains(seeker)) {
                continue;
            }
            RetrievalResultView view = retrieveAndFilter(seeker, false);
            UUID partner = pickPartner(seeker, view.survivors());
            if (partner != null && !used.contains(partner)) {
                matched++;
                used.add(seeker);
                used.add(partner);
            }
        }
        // Healthy liquidity: at least 40% of accounts form a pair in one pass.
        assertTrue(matched * 2 >= POPULATION * 0.4, "low liquidity matchedPairs=" + matched);
        assertEquals(RetrievalStrategy.EXACT_SCAN, retrieveAndFilter(world.accountsList.get(0), false).strategy());
    }

    @Test
    void starvationRiskIsReducedByWaitRelaxation() {
        // Construct a modest-score pair that fails early threshold but passes after wait relaxation.
        BigDecimal modest = new BigDecimal("0.50");
        assertFalse(WaitingFairnessBonus.meetsSoftThreshold(modest, Duration.ofSeconds(20)));
        assertTrue(WaitingFairnessBonus.meetsSoftThreshold(modest, Duration.ofSeconds(180)));

        // Simulate: long-waiting seeker admits more candidates under soft threshold.
        UUID seeker = world.accountsList.get(0);
        int earlyEligible = countSoftEligible(seeker, Duration.ofSeconds(20));
        int lateEligible = countSoftEligible(seeker, Duration.ofSeconds(200));
        assertTrue(lateEligible >= earlyEligible);
    }

    @Test
    void approximateShortlistRecallOfExactTopPartnerIsHigh() {
        // Force HNSW path with full population as "ANN" shortlist of top-100 by crude cosine.
        world.forceApproximate = true;
        world.partitionSizeOverride = 50_000;

        int hits = 0;
        int trials = 40;
        for (int t = 0; t < trials; t++) {
            UUID seeker = world.accountsList.get(t);
            // Exact best among full set (hard-filtered).
            List<MatchCandidate> all = world.listEligibleInPartition(partition, seeker);
            List<MatchCandidate> exactSurvivors = hardFilter.filterAll(
                    new FilterContext(seeker, partition, List.of(), "1"), all);
            UUID exactBest = pickPartner(seeker, exactSurvivors);
            if (exactBest == null) {
                continue;
            }

            // ANN shortlist: top 100 by vector cosine proxy, then hard filter + exact score.
            world.prepareHnswShortlist(seeker, 100);
            RetrievalResultView ann = retrieveAndFilter(seeker, true);
            boolean recalled = ann.survivors().stream().anyMatch(c -> c.accountId().equals(exactBest));
            if (recalled) {
                hits++;
            }
        }
        double recall = hits / (double) trials;
        assertTrue(recall >= 0.7, "ANN shortlist recall too low: " + recall);
    }

    @Test
    void fairnessOrdersLongerWaitAboveShorterWhenScoresTie() {
        UUID seeker = world.accountsList.get(0);
        UUID longWaiter = world.accountsList.get(2);
        UUID shortWaiter = world.accountsList.get(3);
        // Identical vectors → equal affinity.
        world.vectors.put(seeker, unit(1));
        world.vectors.put(longWaiter, unit(1));
        world.vectors.put(shortWaiter, unit(1));
        MatchCandidate longC = world.asCandidate(longWaiter, Duration.ofSeconds(150));
        MatchCandidate shortC = world.asCandidate(shortWaiter, Duration.ofSeconds(20));
        assertTrue(ties.compareDeterministic(longC, shortC) < 0);
        assertEquals(longWaiter, ties.selectBest(List.of(shortC, longC)).accountId());
    }

    private int countSoftEligible(UUID seeker, Duration seekerWait) {
        List<MatchCandidate> all = world.listEligibleInPartition(partition, seeker);
        List<MatchCandidate> survivors = hardFilter.filterAll(
                new FilterContext(seeker, partition, List.of(), "1"), all);
        int count = 0;
        BigDecimal[] sv = world.vectors.get(seeker);
        for (MatchCandidate c : survivors) {
            ScoreResult score = score(seeker, sv, c, seekerWait);
            if (score.available()
                    && WaitingFairnessBonus.meetsSoftThreshold(score.pairScore(), seekerWait)) {
                count++;
            }
        }
        return count;
    }

    private RetrievalResultView retrieveAndFilter(UUID seeker, boolean approx) {
        if (approx) {
            world.forceApproximate = true;
            world.partitionSizeOverride = 50_000;
        } else {
            world.forceApproximate = false;
            world.partitionSizeOverride = -1;
        }
        var result = retrieval.retrieve(new RetrievalRequest(
                partition, seeker, world.vectors.get(seeker)));
        List<MatchCandidate> survivors = hardFilter.filterAll(
                new FilterContext(seeker, partition, List.of(), "1"), result.candidates());
        return new RetrievalResultView(result.strategy(), survivors);
    }

    private UUID pickPartner(UUID seeker, List<MatchCandidate> survivors) {
        if (survivors.isEmpty()) {
            return null;
        }
        BigDecimal[] sv = world.vectors.get(seeker);
        List<Scored> scored = new ArrayList<>();
        for (MatchCandidate c : survivors) {
            ScoreResult s = score(seeker, sv, c, Duration.ofSeconds(60));
            if (s.available()
                    && WaitingFairnessBonus.meetsSoftThreshold(s.pairScore(), Duration.ofSeconds(60))) {
                scored.add(new Scored(c, s.pairScore()));
            }
        }
        if (scored.isEmpty()) {
            return null;
        }
        scored.sort(Comparator.comparing(Scored::score).reversed()
                .thenComparing((a, b) -> ties.compareDeterministic(a.candidate(), b.candidate())));
        return scored.get(0).candidate().accountId();
    }

    private ScoreResult score(UUID seeker, BigDecimal[] sv, MatchCandidate c, Duration seekerWait) {
        return scores.calculate(new ScoreInput(
                sv,
                world.vectors.get(c.accountId()),
                PairScoreCalculator.unitConfidences(),
                PairScoreCalculator.unitConfidences(),
                true,
                true,
                seekerWait,
                c.wait(),
                "global",
                "global",
                MediaViability.HIGH,
                MediaViability.HIGH,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                null));
    }

    private record RetrievalResultView(RetrievalStrategy strategy, List<MatchCandidate> survivors) {}

    private record Scored(MatchCandidate candidate, BigDecimal score) {}

    private static String pairKey(UUID a, UUID b) {
        return a.compareTo(b) < 0 ? a + ":" + b : b + ":" + a;
    }

    private static BigDecimal[] unit(double v) {
        BigDecimal[] arr = new BigDecimal[WeightedCosineSimilarity.DIMENSION_COUNT];
        Arrays.fill(arr, BigDecimal.valueOf(v));
        return arr;
    }

    private static final class SimulationWorld
            implements ExactPartitionCandidatePort, ApproximateVectorCandidatePort {
        final Accounts accounts = new Accounts();
        final Boundaries boundaries = new Boundaries();
        final LiveContexts live = new LiveContexts();
        final FakeExclusions exclusions = new FakeExclusions();
        final List<UUID> accountsList = new ArrayList<>();
        final Map<UUID, BigDecimal[]> vectors = new HashMap<>();
        final Map<UUID, Duration> waits = new HashMap<>();
        QueuePartition partition;
        boolean forceApproximate;
        long partitionSizeOverride = -1;
        List<MatchCandidate> hnswShortlist = List.of();

        void seedPopulation(QueuePartition partition, int n) {
            this.partition = partition;
            for (int i = 0; i < n; i++) {
                UUID id = UUID.randomUUID();
                accountsList.add(id);
                accounts.active.add(id);
                live.tryClaimQueue(id, UUID.randomUUID());
                // Cluster vectors so some pairs are highly compatible.
                double polarity = (i % 5) - 2;
                vectors.put(id, unit(Math.tanh(polarity * 0.4)));
                waits.put(id, Duration.ofSeconds(10 + (i % 50) * 4L));
            }
        }

        MatchCandidate asCandidate(UUID id, Duration wait) {
            return new MatchCandidate(
                    id,
                    partition,
                    T0.minus(wait),
                    wait,
                    BigDecimal.ONE,
                    0,
                    "v1",
                    null);
        }

        void prepareHnswShortlist(UUID seeker, int k) {
            BigDecimal[] sv = vectors.get(seeker);
            List<MatchCandidate> all = listEligibleInPartition(partition, seeker);
            all.sort(Comparator.comparingDouble((MatchCandidate c) -> {
                        BigDecimal[] ov = vectors.get(c.accountId());
                        double dot = 0;
                        double na = 0;
                        double nb = 0;
                        for (int i = 0; i < 32; i++) {
                            double a = sv[i].doubleValue();
                            double b = ov[i].doubleValue();
                            dot += a * b;
                            na += a * a;
                            nb += b * b;
                        }
                        return -(dot / (Math.sqrt(na) * Math.sqrt(nb) + 1e-9));
                    }));
            hnswShortlist = all.stream().limit(k).toList();
        }

        @Override
        public List<MatchCandidate> listEligibleInPartition(
                QueuePartition partition, UUID seekerAccountId) {
            List<MatchCandidate> list = new ArrayList<>();
            for (UUID id : accountsList) {
                if (id.equals(seekerAccountId)) {
                    continue;
                }
                list.add(asCandidate(id, waits.get(id)));
            }
            return list;
        }

        @Override
        public long partitionSize(QueuePartition partition) {
            if (partitionSizeOverride >= 0) {
                return partitionSizeOverride;
            }
            return forceApproximate ? 50_000 : accountsList.size();
        }

        @Override
        public List<MatchCandidate> approximateTopK(
                QueuePartition partition,
                UUID seekerAccountId,
                BigDecimal[] seekerVector,
                int limit) {
            if (hnswShortlist.isEmpty()) {
                prepareHnswShortlist(seekerAccountId, limit);
            }
            return hnswShortlist.stream().limit(limit).toList();
        }
    }

    private static final class FakeExclusions implements PairExclusionPort {
        final Set<String> blocked = new HashSet<>();

        @Override
        public boolean isBlocked(UUID accountA, UUID accountB) {
            return blocked.contains(pairKey(accountA, accountB));
        }

        @Override
        public boolean isSeverePairExcluded(UUID accountA, UUID accountB) {
            return false;
        }
    }
}
