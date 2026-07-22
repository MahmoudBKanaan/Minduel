package com.minduel.catalogue.infrastructure.persistence;

import com.minduel.catalogue.domain.QuestionLocalisation;
import com.minduel.catalogue.domain.QuestionLocalisationRepository;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class QuestionLocalisationRepositoryAdapter implements QuestionLocalisationRepository {
    private final SpringDataQuestionLocalisationRepository localisations;

    QuestionLocalisationRepositoryAdapter(SpringDataQuestionLocalisationRepository localisations) {
        this.localisations = localisations;
    }

    @Override
    @Transactional
    public QuestionLocalisation create(QuestionLocalisation localisation) {
        return toDomain(localisations.saveAndFlush(new QuestionLocalisationEntity(
                localisation.questionVersionId(),
                localisation.wording(),
                localisation.explanation(),
                localisation.tags())));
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
