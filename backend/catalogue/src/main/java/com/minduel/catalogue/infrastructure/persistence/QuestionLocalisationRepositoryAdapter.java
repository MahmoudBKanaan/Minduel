package com.minduel.catalogue.infrastructure.persistence;

import com.minduel.catalogue.domain.QuestionLocalisation;
import com.minduel.catalogue.domain.QuestionLocalisationRepository;
import jakarta.persistence.EntityManager;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class QuestionLocalisationRepositoryAdapter implements QuestionLocalisationRepository {
    private final SpringDataQuestionLocalisationRepository localisations;
    private final EntityManager entityManager;

    QuestionLocalisationRepositoryAdapter(
            SpringDataQuestionLocalisationRepository localisations, EntityManager entityManager) {
        this.localisations = localisations;
        this.entityManager = entityManager;
    }

    @Override
    @Transactional
    public QuestionLocalisation create(QuestionLocalisation localisation) {
        QuestionLocalisationEntity entity = new QuestionLocalisationEntity(
                localisation.questionVersionId(),
                localisation.wording(),
                localisation.explanation(),
                localisation.tags());
        entityManager.persist(entity);
        entityManager.flush();
        return toDomain(entity);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<QuestionLocalisation> findByVersion(UUID questionVersionId) {
        return localisations
                .findByQuestionVersionId(questionVersionId)
                .map(QuestionLocalisationRepositoryAdapter::toDomain);
    }

    private static QuestionLocalisation toDomain(QuestionLocalisationEntity entity) {
        return new QuestionLocalisation(
                entity.getQuestionVersionId(), entity.getWording(), entity.getExplanation(), entity.getTags());
    }
}
