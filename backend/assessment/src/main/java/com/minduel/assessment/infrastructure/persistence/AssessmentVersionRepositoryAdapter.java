package com.minduel.assessment.infrastructure.persistence;

import com.minduel.assessment.domain.AssessmentVersion;
import com.minduel.assessment.domain.AssessmentVersionRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class AssessmentVersionRepositoryAdapter implements AssessmentVersionRepository {
    private final SpringDataAssessmentVersionRepository versions;

    AssessmentVersionRepositoryAdapter(SpringDataAssessmentVersionRepository versions) {
        this.versions = versions;
    }

    @Override
    @Transactional
    public AssessmentVersion create(AssessmentVersion version) {
        return toDomain(versions.saveAndFlush(new AssessmentVersionEntity(
                version.id(),
                version.semanticVersion(),
                version.lifecycle(),
                version.expectedItems(),
                version.algorithmVersion(),
                version.contentHash(),
                version.approvedBy(),
                version.publishedAt(),
                version.createdAt())));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AssessmentVersion> findById(UUID id) {
        return versions.findById(id).map(AssessmentVersionRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AssessmentVersion> findBySemanticVersion(String semanticVersion) {
        return versions.findBySemanticVersion(semanticVersion).map(AssessmentVersionRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AssessmentVersion> findActive() {
        return versions.findByLifecycleOrderByPublishedAtDesc("ACTIVE").stream()
                .map(AssessmentVersionRepositoryAdapter::toDomain)
                .toList();
    }

    @Override
    @Transactional
    public boolean activate(UUID id, String expectedLifecycle, UUID approvedBy, Instant publishedAt) {
        return versions.activateIfLifecycle(id, expectedLifecycle, approvedBy, publishedAt) == 1;
    }

    private static AssessmentVersion toDomain(AssessmentVersionEntity entity) {
        return new AssessmentVersion(
                entity.getId(),
                entity.getSemanticVersion(),
                entity.getLifecycle(),
                entity.getExpectedItems(),
                entity.getAlgorithmVersion(),
                entity.getContentHash(),
                entity.getApprovedBy(),
                entity.getPublishedAt(),
                entity.getCreatedAt());
    }
}
