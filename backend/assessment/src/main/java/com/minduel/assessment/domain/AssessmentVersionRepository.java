package com.minduel.assessment.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AssessmentVersionRepository {
    AssessmentVersion create(AssessmentVersion version);

    Optional<AssessmentVersion> findById(UUID id);

    Optional<AssessmentVersion> findBySemanticVersion(String semanticVersion);

    List<AssessmentVersion> findActive();

    boolean activate(UUID id, String expectedLifecycle, UUID approvedBy, Instant publishedAt);
}
