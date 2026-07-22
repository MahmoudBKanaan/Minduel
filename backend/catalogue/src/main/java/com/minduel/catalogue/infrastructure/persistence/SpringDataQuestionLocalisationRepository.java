package com.minduel.catalogue.infrastructure.persistence;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

/** Internal storage mechanism; domain callers use QuestionLocalisationRepository. */
interface SpringDataQuestionLocalisationRepository
        extends Repository<QuestionLocalisationEntity, UUID> {
    QuestionLocalisationEntity saveAndFlush(QuestionLocalisationEntity localisation);

    Optional<QuestionLocalisationEntity> findByQuestionVersionId(UUID questionVersionId);
}
