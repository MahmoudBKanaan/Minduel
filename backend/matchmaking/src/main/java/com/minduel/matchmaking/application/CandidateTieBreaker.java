package com.minduel.matchmaking.application;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.random.RandomGenerator;
import org.springframework.stereotype.Service;

/**
 * Deterministic-then-secure candidate tie-breaking (KB §11.5).
 *
 * <p>Order:
 *
 * <ol>
 *   <li>Longer wait time
 *   <li>Fewer recent rematches with the seeker
 *   <li>Higher mean vector confidence
 *   <li>Cryptographically secure random selection among remaining exact ties
 * </ol>
 */
@Service
public class CandidateTieBreaker {
    private final RandomGenerator secureRandom;

    @org.springframework.beans.factory.annotation.Autowired
    public CandidateTieBreaker() {
        this(new SecureRandom());
    }

    /** Package/test injection of a deterministic RNG is allowed only for tests. */
    public CandidateTieBreaker(RandomGenerator secureRandom) {
        this.secureRandom = Objects.requireNonNull(secureRandom, "secureRandom");
    }

    /**
     * Compares two candidates without randomness. Returns 0 only when wait, rematch count and
     * confidence are equal (caller may then apply secure random).
     */
    public int compareDeterministic(MatchCandidate a, MatchCandidate b) {
        Objects.requireNonNull(a, "a");
        Objects.requireNonNull(b, "b");
        // Longer wait first.
        int byWait = b.waitDuration().compareTo(a.waitDuration());
        if (byWait != 0) {
            return byWait;
        }
        // Fewer recent rematches first.
        int byRematch = Integer.compare(a.recentRematchCountWithSeeker(), b.recentRematchCountWithSeeker());
        if (byRematch != 0) {
            return byRematch;
        }
        // Higher confidence first.
        return b.meanVectorConfidence().compareTo(a.meanVectorConfidence());
    }

    /**
     * Sorts candidates by wait → rematch → confidence; uses cryptographically secure random only
     * for exact ties on those three keys (stable relative order among non-ties).
     */
    public List<MatchCandidate> order(List<MatchCandidate> candidates) {
        Objects.requireNonNull(candidates, "candidates");
        if (candidates.isEmpty()) {
            return List.of();
        }
        List<MatchCandidate> sorted = new ArrayList<>(candidates);
        sorted.sort((a, b) -> {
            int cmp = compareDeterministic(a, b);
            if (cmp != 0) {
                return cmp;
            }
            // Exact tie: secure coin flip (−1 or +1), never 0 so sort is total.
            return secureRandom.nextBoolean() ? -1 : 1;
        });
        return List.copyOf(sorted);
    }

    /**
     * Selects the single best candidate: deterministic ranking, secure random among a prefix of
     * exact ties with the current leader.
     */
    public MatchCandidate selectBest(List<MatchCandidate> candidates) {
        Objects.requireNonNull(candidates, "candidates");
        if (candidates.isEmpty()) {
            throw new IllegalArgumentException("candidates must not be empty");
        }
        List<MatchCandidate> leaders = deterministicLeaders(candidates);
        if (leaders.size() == 1) {
            return leaders.get(0);
        }
        if (leaders.size() == 2) {
            return leaders.get(secureRandom.nextBoolean() ? 0 : 1);
        }
        return leaders.get(secureRandom.nextInt(leaders.size()));
    }

    /**
     * Returns candidates tied for first place under deterministic criteria (before secure random).
     * Useful for audits; production selection uses {@link #selectBest(List)}.
     */
    public List<MatchCandidate> deterministicLeaders(List<MatchCandidate> candidates) {
        Objects.requireNonNull(candidates, "candidates");
        if (candidates.isEmpty()) {
            return List.of();
        }
        // compareDeterministic(a,b) < 0 means a ranks better than b.
        MatchCandidate best = candidates.get(0);
        for (int i = 1; i < candidates.size(); i++) {
            if (compareDeterministic(candidates.get(i), best) < 0) {
                best = candidates.get(i);
            }
        }
        List<MatchCandidate> leaders = new ArrayList<>();
        for (MatchCandidate c : candidates) {
            if (compareDeterministic(c, best) == 0) {
                leaders.add(c);
            }
        }
        return List.copyOf(leaders);
    }

    /** Comparator for deterministic ranking only (no random). */
    public Comparator<MatchCandidate> deterministicComparator() {
        return this::compareDeterministic;
    }

    /** Exposes whether two candidates are exact ties on ranking keys. */
    public boolean isExactTie(MatchCandidate a, MatchCandidate b) {
        return compareDeterministic(a, b) == 0;
    }

    public static boolean equalConfidence(BigDecimal a, BigDecimal b) {
        return a.compareTo(b) == 0;
    }
}
