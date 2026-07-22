package com.minduel.catalogue.infrastructure.persistence;

import com.minduel.catalogue.domain.QuestionVersion;
import com.minduel.catalogue.domain.QuestionVersionRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class QuestionVersionRepositoryAdapter implements QuestionVersionRepository {
    private final SpringDataQuestionVersionRepository versions;

    QuestionVersionRepositoryAdapter(SpringDataQuestionVersionRepository versions) {
        this.versions = versions;
    }

    @Override
    @Transactional
    public QuestionVersion create(QuestionVersion version) {
        return toDomain(versions.saveAndFlush(new QuestionVersionEntity(
                version.id(),
                version.questionId(),
                version.version(),
                version.language(),
                version.lifecycle(),
                version.difficulty(),
                version.safetyClass(),
                version.scoringGuidance(),
                version.sourceRef(),
                version.licenceRef(),
                version.contentHash(),
                version.authorId(),
                version.approverId(),
                version.activatedAt())));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<QuestionVersion> findById(UUID id) {
        return versions.findById(id).map(QuestionVersionRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<QuestionVersion> findIdentity(UUID questionId, int version, String language) {
        return versions.findByQuestionIdAndVersionAndLanguage(questionId, version, language)
                .map(QuestionVersionRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<QuestionVersion> findActiveByLanguage(String language) {
        return versions.findByLifecycleAndLanguageOrderByActivatedAtDesc("ACTIVE", language).stream()
                .map(QuestionVersionRepositoryAdapter::toDomain)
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

    private static QuestionVersion toDomain(QuestionVersionEntity entity) {
        return QuestionVersion.identity(
                entity.getId(),
                entity.getQuestionId(),
                entity.getVersion(),
                entity.getLanguage(),
                entity.getLifecycle(),
                entity.getDifficulty(),
                entity.getSafetyClass(),
                entity.getScoringGuidance(),
                entity.getSourceRef(),
                entity.getLicenceRef(),
                entity.getContentHash(),
                entity.getAuthorId(),
                entity.getApproverId(),
                entity.getActivatedAt());
    }
}
