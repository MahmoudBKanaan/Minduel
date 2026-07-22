package com.minduel.assessment.application;

import com.minduel.assessment.domain.AffinityVector;
import com.minduel.assessment.domain.AffinityVectorRepository;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Owner control over future Affinity Vector matching use (KB FR-005 / FR-008 / D-007). Matching-use
 * is independent of profile field visibility and of vector deletion or historical supersession
 * metadata — it only toggles whether the current vector may be considered for matching.
 */
@Service
public class MatchingUseService {
    private final AffinityVectorRepository vectors;

    public MatchingUseService(AffinityVectorRepository vectors) {
        this.vectors = Objects.requireNonNull(vectors, "vectors");
    }

    public record MatchingUseState(
            UUID accountId, UUID vectorId, boolean matchingEnabled, boolean hasCurrentVector) {
        public MatchingUseState {
            Objects.requireNonNull(accountId, "accountId");
        }
    }

    /**
     * Enables or disables future matching use for the account's current (non-superseded) vector.
     * Does not delete the vector, rewrite dimension values, or change profile visibility settings.
     */
    @Transactional
    public MatchingUseState setMatchingUse(UUID accountId, boolean matchingEnabled) {
        Objects.requireNonNull(accountId, "accountId");
        Optional<AffinityVector> current = vectors.findCurrentByAccount(accountId);
        if (current.isEmpty()) {
            throw new ObjectForbiddenException();
        }
        boolean updated = vectors.updateMatchingEnabled(accountId, matchingEnabled);
        if (!updated) {
            throw new StateConflictException();
        }
        AffinityVector after = vectors
                .findCurrentByAccount(accountId)
                .orElseThrow(StateConflictException::new);
        if (after.matchingEnabled() != matchingEnabled) {
            // In-memory adapters must honour the update; surface conflict if not reflected.
            throw new StateConflictException();
        }
        return new MatchingUseState(accountId, after.id(), after.matchingEnabled(), true);
    }

    @Transactional
    public MatchingUseState enable(UUID accountId) {
        return setMatchingUse(accountId, true);
    }

    @Transactional
    public MatchingUseState disable(UUID accountId) {
        return setMatchingUse(accountId, false);
    }

    @Transactional(readOnly = true)
    public MatchingUseState getMatchingUse(UUID accountId) {
        Objects.requireNonNull(accountId, "accountId");
        Optional<AffinityVector> current = vectors.findCurrentByAccount(accountId);
        if (current.isEmpty()) {
            return new MatchingUseState(accountId, null, false, false);
        }
        AffinityVector vector = current.get();
        return new MatchingUseState(accountId, vector.id(), vector.matchingEnabled(), true);
    }

    /** True when the account has a current vector with matching enabled. */
    @Transactional(readOnly = true)
    public boolean isEligibleForMatching(UUID accountId) {
        Objects.requireNonNull(accountId, "accountId");
        return vectors
                .findCurrentByAccount(accountId)
                .map(AffinityVector::matchingEnabled)
                .orElse(false);
    }
}
