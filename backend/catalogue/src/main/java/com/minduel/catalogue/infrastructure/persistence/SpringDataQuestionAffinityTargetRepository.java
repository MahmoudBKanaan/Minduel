package com.minduel.catalogue.infrastructure.persistence;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

/** Internal storage mechanism; domain callers use QuestionAffinityTargetRepository. */
interface SpringDataQuestionAffinityTargetRepository
        extends Repository<QuestionAffinityTargetEntity, UUID> {
    QuestionAffinityTargetEntity saveAndFlush(QuestionAffinityTargetEntity target);

    Optional<QuestionAffinityTargetEntity> findByQuestionVersionId(UUID questionVersionId);
}
