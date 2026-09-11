package com.minduel.assessment.application;

import com.minduel.assessment.domain.AffinityVector;
import com.minduel.assessment.domain.AffinityVectorRepository;
import com.minduel.assessment.domain.AssessmentVersion;
import com.minduel.assessment.domain.AssessmentVersionRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Assessment retake policy (KB): 30-day cooldown unless a support-approved override or a new major
 * content version applies.
 */
@Service
public class AssessmentRetakePolicy {
    public static final Duration DEFAULT_COOLDOWN = Duration.ofDays(30);

    private final AffinityVectorRepository vectors;
    private final AssessmentVersionRepository versions;
    private final Clock clock;
    private final Duration cooldown;

    @org.springframework.beans.factory.annotation.Autowired
    public AssessmentRetakePolicy(AffinityVectorRepository vectors, AssessmentVersionRepository versions, Clock clock) {
        this(vectors, versions, clock, DEFAULT_COOLDOWN);
    }

    public AssessmentRetakePolicy(
            AffinityVectorRepository vectors, AssessmentVersionRepository versions, Clock clock, Duration cooldown) {
        this.vectors = Objects.requireNonNull(vectors, "vectors");
        this.versions = Objects.requireNonNull(versions, "versions");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.cooldown = Objects.requireNonNull(cooldown, "cooldown");
        if (cooldown.isZero() || cooldown.isNegative()) {
            throw new IllegalArgumentException("cooldown must be positive");
        }
    }

    public enum DenialReason {
        COOLDOWN_ACTIVE
    }

    public record RetakeDecision(boolean allowed, Optional<DenialReason> reason, Optional<Instant> cooldownEndsAt) {
        public static RetakeDecision allow() {
            return new RetakeDecision(true, Optional.empty(), Optional.empty());
        }

        public static RetakeDecision denyCooldown(Instant endsAt) {
            return new RetakeDecision(false, Optional.of(DenialReason.COOLDOWN_ACTIVE), Optional.of(endsAt));
        }
    }

    public RetakeDecision evaluate(UUID accountId, UUID targetAssessmentVersionId) {
        return evaluate(accountId, targetAssessmentVersionId, false);
    }

    /**
     * @param supportOverride when true, support-approved correction bypasses the 30-day cooldown
     */
    public RetakeDecision evaluate(UUID accountId, UUID targetAssessmentVersionId, boolean supportOverride) {
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(targetAssessmentVersionId, "targetAssessmentVersionId");
        Instant now = clock.instant();

        Optional<AffinityVector> current = vectors.findCurrentByAccount(accountId);
        if (current.isEmpty()) {
            return RetakeDecision.allow();
        }
        if (supportOverride) {
            return RetakeDecision.allow();
        }

        AffinityVector vector = current.get();
        if (isMajorVersionUpgrade(vector.assessmentVersionId(), targetAssessmentVersionId)) {
            return RetakeDecision.allow();
        }

        Instant ends = vector.createdAt().plus(cooldown);
        if (now.isBefore(ends)) {
            return RetakeDecision.denyCooldown(ends);
        }
        return RetakeDecision.allow();
    }

    public void requireAllowed(UUID accountId, UUID targetAssessmentVersionId, boolean supportOverride) {
        RetakeDecision decision = evaluate(accountId, targetAssessmentVersionId, supportOverride);
        if (!decision.allowed()) {
            throw new ObjectForbiddenException();
        }
    }

    private boolean isMajorVersionUpgrade(UUID previousVersionId, UUID targetVersionId) {
        if (previousVersionId.equals(targetVersionId)) {
            return false;
        }
        Optional<AssessmentVersion> previous = findVersion(previousVersionId);
        Optional<AssessmentVersion> target = findVersion(targetVersionId);
        if (previous.isEmpty() || target.isEmpty()) {
            // Unknown mapping: treat different version ids as not automatically a major upgrade.
            return false;
        }
        int prevMajor = major(previous.get().semanticVersion());
        int nextMajor = major(target.get().semanticVersion());
        return nextMajor > prevMajor;
    }

    private Optional<AssessmentVersion> findVersion(UUID id) {
        return versions.findById(id);
    }

    public static int major(String semanticVersion) {
        Objects.requireNonNull(semanticVersion, "semanticVersion");
        String head = semanticVersion.strip().split("[.+-]", 2)[0];
        try {
            return Integer.parseInt(head);
        } catch (NumberFormatException ex) {
            // Non-numeric leading token: compare full string inequality only via id path.
            return 0;
        }
    }
}
