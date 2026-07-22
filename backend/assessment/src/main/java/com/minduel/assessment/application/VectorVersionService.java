package com.minduel.assessment.application;

import com.minduel.assessment.domain.AffinityConfidence32;
import com.minduel.assessment.domain.AffinityVector;
import com.minduel.assessment.domain.AffinityVector32;
import com.minduel.assessment.domain.AffinityVectorRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Creates immutable Affinity Vector version records and supersedes the prior current vector without
 * rewriting historical value columns (KB §5.3 / PRIV-004). Historical battles keep the prior vector
 * version id; only {@code superseded_at} (and matching eligibility) change on the previous current
 * row.
 */
@Service
public class VectorVersionService {
    private final AffinityVectorRepository vectors;
    private final Clock clock;

    public VectorVersionService(AffinityVectorRepository vectors, Clock clock) {
        this.vectors = Objects.requireNonNull(vectors, "vectors");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public record PublishCommand(
            UUID accountId,
            UUID assessmentVersionId,
            String vectorVersion,
            String algorithmVersion,
            AffinityVector32 values,
            AffinityConfidence32 confidence,
            Map<String, Object> qualityFlags,
            boolean matchingEnabled) {
        public PublishCommand {
            Objects.requireNonNull(accountId, "accountId");
            Objects.requireNonNull(assessmentVersionId, "assessmentVersionId");
            Objects.requireNonNull(vectorVersion, "vectorVersion");
            Objects.requireNonNull(algorithmVersion, "algorithmVersion");
            Objects.requireNonNull(values, "values");
            Objects.requireNonNull(confidence, "confidence");
            qualityFlags = Map.copyOf(Objects.requireNonNull(qualityFlags, "qualityFlags"));
        }
    }

    public record PublishResult(AffinityVector current, Optional<UUID> supersededVectorId) {
        public PublishResult {
            Objects.requireNonNull(current, "current");
            supersededVectorId = Objects.requireNonNull(supersededVectorId, "supersededVectorId");
        }

        public boolean supersededPrior() {
            return supersededVectorId.isPresent();
        }
    }

    /**
     * Inserts a new immutable current vector for the account. If a current vector already exists, it
     * is superseded first (historical values remain intact and addressable by id).
     */
    @Transactional
    public PublishResult publish(PublishCommand command) {
        Objects.requireNonNull(command, "command");
        Instant now = clock.instant();

        Optional<AffinityVector> prior = vectors.findCurrentByAccount(command.accountId());
        Optional<UUID> supersededId = Optional.empty();
        if (prior.isPresent()) {
            AffinityVector previous = prior.get();
            // Capture immutable snapshot of historical values before supersede (must remain equal).
            float[] historicalValues = previous.values();
            boolean superseded = vectors.supersedeCurrent(previous.id(), command.accountId(), now);
            if (!superseded) {
                throw new StateConflictException();
            }
            AffinityVector after = vectors
                    .findById(previous.id())
                    .orElseThrow(StateConflictException::new);
            assertHistoricalValuesUnchanged(historicalValues, after.values());
            if (after.supersededAt() == null) {
                throw new StateConflictException();
            }
            supersededId = Optional.of(previous.id());
        }

        float[] pgValues = command.values().toFloatArray();
        AffinityVector created = vectors.create(new AffinityVector(
                UUID.randomUUID(),
                command.accountId(),
                command.assessmentVersionId(),
                command.vectorVersion(),
                command.algorithmVersion(),
                pgValues,
                command.confidence().toArray(),
                command.qualityFlags(),
                command.matchingEnabled(),
                now,
                null));

        AffinityVector current = vectors
                .findCurrentByAccount(command.accountId())
                .orElseThrow(StateConflictException::new);
        if (!current.id().equals(created.id())) {
            throw new StateConflictException();
        }
        return new PublishResult(created, supersededId);
    }

    /** Loads a vector by id, including superseded historical records. */
    @Transactional(readOnly = true)
    public Optional<AffinityVector> findById(UUID vectorId) {
        Objects.requireNonNull(vectorId, "vectorId");
        return vectors.findById(vectorId);
    }

    @Transactional(readOnly = true)
    public Optional<AffinityVector> findCurrent(UUID accountId) {
        Objects.requireNonNull(accountId, "accountId");
        return vectors.findCurrentByAccount(accountId);
    }

    private static void assertHistoricalValuesUnchanged(float[] before, float[] after) {
        if (before.length != after.length) {
            throw new StateConflictException();
        }
        for (int i = 0; i < before.length; i++) {
            if (Float.compare(before[i], after[i]) != 0) {
                throw new StateConflictException();
            }
        }
    }
}
