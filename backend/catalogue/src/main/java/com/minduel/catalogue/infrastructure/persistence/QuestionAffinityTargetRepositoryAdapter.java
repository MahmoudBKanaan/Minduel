package com.minduel.catalogue.infrastructure.persistence;

import com.minduel.catalogue.domain.QuestionAffinityTarget;
import com.minduel.catalogue.domain.QuestionAffinityTargetRepository;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class QuestionAffinityTargetRepositoryAdapter implements QuestionAffinityTargetRepository {
    private final SpringDataQuestionAffinityTargetRepository targets;

    QuestionAffinityTargetRepositoryAdapter(SpringDataQuestionAffinityTargetRepository targets) {
        this.targets = targets;
    }

    @Override
    @Transactional
    public QuestionAffinityTarget create(QuestionAffinityTarget target) {
        return toDomain(targets.saveAndFlush(new QuestionAffinityTargetEntity(
                target.questionVersionId(), target.values(), target.neutral(), target.algorithmVersion())));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<QuestionAffinityTarget> findByVersion(UUID questionVersionId) {
        return targets.findByQuestionVersionId(questionVersionId)
                .map(QuestionAffinityTargetRepositoryAdapter::toDomain);
    }

    private static QuestionAffinityTarget toDomain(QuestionAffinityTargetEntity entity) {
        return new QuestionAffinityTarget(
                entity.getQuestionVersionId(), entity.getValues(), entity.isNeutral(),
                entity.getAlgorithmVersion());
    }
}
