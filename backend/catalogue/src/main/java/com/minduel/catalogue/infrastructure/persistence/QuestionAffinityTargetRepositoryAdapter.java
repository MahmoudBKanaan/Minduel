package com.minduel.catalogue.infrastructure.persistence;

import com.minduel.catalogue.domain.QuestionAffinityTarget;
import com.minduel.catalogue.domain.QuestionAffinityTargetRepository;
import jakarta.persistence.EntityManager;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class QuestionAffinityTargetRepositoryAdapter implements QuestionAffinityTargetRepository {
    private final SpringDataQuestionAffinityTargetRepository targets;
    private final EntityManager entityManager;

    QuestionAffinityTargetRepositoryAdapter(
            SpringDataQuestionAffinityTargetRepository targets, EntityManager entityManager) {
        this.targets = targets;
        this.entityManager = entityManager;
    }

    @Override
    @Transactional
    public QuestionAffinityTarget create(QuestionAffinityTarget target) {
        QuestionAffinityTargetEntity entity = new QuestionAffinityTargetEntity(
                target.questionVersionId(), target.values(), target.neutral(), target.algorithmVersion());
        entityManager.persist(entity);
        entityManager.flush();
        return toDomain(entity);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<QuestionAffinityTarget> findByVersion(UUID questionVersionId) {
        return targets.findByQuestionVersionId(questionVersionId)
                .map(QuestionAffinityTargetRepositoryAdapter::toDomain);
    }

    private static QuestionAffinityTarget toDomain(QuestionAffinityTargetEntity entity) {
        return new QuestionAffinityTarget(
                entity.getQuestionVersionId(), entity.getValues(), entity.isNeutral(), entity.getAlgorithmVersion());
    }
}
