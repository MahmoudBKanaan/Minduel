package com.minduel.catalogue.infrastructure.persistence;

import com.minduel.catalogue.domain.CompetitionVersion;
import com.minduel.catalogue.domain.CompetitionVersionRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class CompetitionVersionRepositoryAdapter implements CompetitionVersionRepository {
    private final SpringDataCompetitionVersionRepository versions;

    CompetitionVersionRepositoryAdapter(SpringDataCompetitionVersionRepository versions) {
        this.versions = versions;
    }

    @Override
    @Transactional
    public CompetitionVersion create(CompetitionVersion version) {
        return toDomain(versions.saveAndFlush(new CompetitionVersionEntity(
                version.id(),
                version.competitionId(),
                version.version(),
                version.language(),
                version.lifecycle(),
                version.difficulty(),
                version.durationMinutes(),
                version.safetyClass(),
                version.contentHash(),
                version.authorId(),
                version.approverId(),
                version.activatedAt())));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<CompetitionVersion> findById(UUID id) {
        return versions.findById(id).map(CompetitionVersionRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<CompetitionVersion> findIdentity(UUID competitionId, int version, String language) {
        return versions.findByCompetitionIdAndVersionAndLanguage(competitionId, version, language)
                .map(CompetitionVersionRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<CompetitionVersion> findActiveByLanguage(String language) {
        return versions.findByLifecycleAndLanguageOrderByActivatedAtDesc("ACTIVE", language).stream()
                .map(CompetitionVersionRepositoryAdapter::toDomain)
                .toList();
    }

    @Override
    @Transactional
    public boolean activate(UUID id, String expectedLifecycle, UUID approverId, Instant activatedAt) {
        return versions.activateIfLifecycle(id, expectedLifecycle, approverId, activatedAt) == 1;
    }

    @Override
    @Transactional
    public boolean suspend(UUID id, String expectedLifecycle) {
        return versions.suspendIfLifecycle(id, expectedLifecycle) == 1;
    }

    private static CompetitionVersion toDomain(CompetitionVersionEntity entity) {
        return CompetitionVersion.identity(
                entity.getId(),
                entity.getCompetitionId(),
                entity.getVersion(),
                entity.getLanguage(),
                entity.getLifecycle(),
                entity.getDifficulty(),
                entity.getDurationMinutes(),
                entity.getSafetyClass(),
                entity.getContentHash(),
                entity.getAuthorId(),
                entity.getApproverId(),
                entity.getActivatedAt());
    }
}
