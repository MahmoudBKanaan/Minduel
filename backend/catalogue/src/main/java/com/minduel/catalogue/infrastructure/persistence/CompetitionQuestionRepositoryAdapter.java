package com.minduel.catalogue.infrastructure.persistence;

import com.minduel.catalogue.domain.CompetitionQuestion;
import com.minduel.catalogue.domain.CompetitionQuestionRepository;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class CompetitionQuestionRepositoryAdapter implements CompetitionQuestionRepository {
    private final SpringDataCompetitionQuestionRepository associations;
    private final EntityManager entityManager;

    CompetitionQuestionRepositoryAdapter(
            SpringDataCompetitionQuestionRepository associations, EntityManager entityManager) {
        this.associations = associations;
        this.entityManager = entityManager;
    }

    @Override
    @Transactional
    public CompetitionQuestion create(CompetitionQuestion association) {
        CompetitionQuestionEntity entity = new CompetitionQuestionEntity(
                association.competitionVersionId(), association.questionVersionId(), association.weight());
        entityManager.persist(entity);
        entityManager.flush();
        return toDomain(entity);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<CompetitionQuestion> find(UUID competitionVersionId, UUID questionVersionId) {
        return associations
                .findByCompetitionVersionIdAndQuestionVersionId(competitionVersionId, questionVersionId)
                .map(CompetitionQuestionRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<CompetitionQuestion> findByCompetitionVersion(UUID competitionVersionId) {
        return associations.findByCompetitionVersionIdOrderByQuestionVersionId(competitionVersionId).stream()
                .map(CompetitionQuestionRepositoryAdapter::toDomain)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<CompetitionQuestion> findByQuestionVersion(UUID questionVersionId) {
        return associations.findByQuestionVersionIdOrderByCompetitionVersionId(questionVersionId).stream()
                .map(CompetitionQuestionRepositoryAdapter::toDomain)
                .toList();
    }

    private static CompetitionQuestion toDomain(CompetitionQuestionEntity entity) {
        return new CompetitionQuestion(
                entity.getCompetitionVersionId(), entity.getQuestionVersionId(), entity.getWeight());
    }
}
