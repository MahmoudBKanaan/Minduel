package com.minduel.matchmaking.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.matchmaking.domain.QueuePartition;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.random.RandomGenerator;
import org.junit.jupiter.api.Test;

final class CandidateTieBreakerTest {
    private final QueuePartition partition = QueuePartition.random("en", "v1", "global");

    @Test
    void prefersLongerWaitTime() {
        MatchCandidate shortWait = candidate(Duration.ofSeconds(10), 0, "0.9");
        MatchCandidate longWait = candidate(Duration.ofSeconds(200), 5, "0.1");
        CandidateTieBreaker breaker = new CandidateTieBreaker(new FixedRandom(true));
        assertTrue(breaker.compareDeterministic(longWait, shortWait) < 0);
        assertEquals(
                longWait.accountId(),
                breaker.selectBest(List.of(shortWait, longWait)).accountId());
    }

    @Test
    void prefersFewerRematchesWhenWaitEqual() {
        MatchCandidate few = candidate(Duration.ofSeconds(60), 0, "0.5");
        MatchCandidate many = candidate(Duration.ofSeconds(60), 3, "0.9");
        CandidateTieBreaker breaker = new CandidateTieBreaker(new FixedRandom(true));
        assertTrue(breaker.compareDeterministic(few, many) < 0);
        assertEquals(few.accountId(), breaker.selectBest(List.of(many, few)).accountId());
    }

    @Test
    void prefersHigherConfidenceWhenWaitAndRematchEqual() {
        MatchCandidate high = candidate(Duration.ofSeconds(60), 1, "0.9");
        MatchCandidate low = candidate(Duration.ofSeconds(60), 1, "0.2");
        CandidateTieBreaker breaker = new CandidateTieBreaker(new FixedRandom(true));
        assertTrue(breaker.compareDeterministic(high, low) < 0);
        assertEquals(high.accountId(), breaker.selectBest(List.of(low, high)).accountId());
    }

    @Test
    void exactTiesUseCryptographicallySecureRandomSelection() {
        MatchCandidate a = candidate(Duration.ofSeconds(60), 0, "0.5");
        MatchCandidate b = candidate(Duration.ofSeconds(60), 0, "0.5");
        assertTrue(new CandidateTieBreaker().isExactTie(a, b));

        // Fixed RNG sequence: first true (a before b), then false (b before a).
        CandidateTieBreaker preferA = new CandidateTieBreaker(new FixedRandom(true));
        CandidateTieBreaker preferB = new CandidateTieBreaker(new FixedRandom(false));
        assertEquals(a.accountId(), preferA.selectBest(List.of(a, b)).accountId());
        assertEquals(b.accountId(), preferB.selectBest(List.of(a, b)).accountId());
    }

    @Test
    void orderAppliesFullTieBreakPolicy() {
        MatchCandidate longer = candidate(Duration.ofSeconds(100), 2, "0.1");
        MatchCandidate shorterFewerRematch = candidate(Duration.ofSeconds(50), 0, "0.1");
        MatchCandidate shorterMoreConf = candidate(Duration.ofSeconds(50), 1, "0.9");
        CandidateTieBreaker breaker = new CandidateTieBreaker(new FixedRandom(true));
        List<MatchCandidate> ordered = breaker.order(List.of(shorterMoreConf, longer, shorterFewerRematch));
        assertEquals(longer.accountId(), ordered.get(0).accountId());
        assertEquals(shorterFewerRematch.accountId(), ordered.get(1).accountId());
        assertEquals(shorterMoreConf.accountId(), ordered.get(2).accountId());
    }

    @Test
    void deterministicLeadersCollectExactTies() {
        MatchCandidate a = candidate(Duration.ofSeconds(60), 0, "0.5");
        MatchCandidate b = candidate(Duration.ofSeconds(60), 0, "0.5");
        MatchCandidate c = candidate(Duration.ofSeconds(10), 0, "0.5");
        List<MatchCandidate> leaders =
                new CandidateTieBreaker(new FixedRandom(true)).deterministicLeaders(List.of(a, b, c));
        Set<UUID> ids = new HashSet<>();
        leaders.forEach(m -> ids.add(m.accountId()));
        assertEquals(2, ids.size());
        assertTrue(ids.contains(a.accountId()));
        assertTrue(ids.contains(b.accountId()));
        assertFalse(ids.contains(c.accountId()));
    }

    @Test
    void defaultConstructorUsesSecureRandom() {
        // Smoke: SecureRandom-backed breaker returns one of the exact-tie candidates.
        MatchCandidate a = candidate(Duration.ofSeconds(60), 0, "0.5");
        MatchCandidate b = candidate(Duration.ofSeconds(60), 0, "0.5");
        MatchCandidate chosen = new CandidateTieBreaker().selectBest(List.of(a, b));
        assertTrue(Set.of(a.accountId(), b.accountId()).contains(chosen.accountId()));
    }

    private MatchCandidate candidate(Duration wait, int rematches, String confidence) {
        return new MatchCandidate(
                UUID.randomUUID(),
                partition,
                Instant.parse("2026-07-19T20:00:00Z"),
                wait,
                new BigDecimal(confidence),
                rematches,
                "v1",
                null);
    }

    /** Deterministic RandomGenerator for exact-tie tests (not for production). */
    private static final class FixedRandom implements RandomGenerator {
        private final boolean nextBoolean;

        FixedRandom(boolean nextBoolean) {
            this.nextBoolean = nextBoolean;
        }

        @Override
        public boolean nextBoolean() {
            return nextBoolean;
        }

        @Override
        public long nextLong() {
            return nextBoolean ? 1L : 0L;
        }
    }
}
