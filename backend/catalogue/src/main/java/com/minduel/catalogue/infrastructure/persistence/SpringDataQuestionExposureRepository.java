package com.minduel.catalogue.infrastructure.persistence;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.repository.Repository;

/** Internal storage mechanism; domain callers use QuestionExposureRepository. */
interface SpringDataQuestionExposureRepository extends Repository<QuestionExposureEntity, UUID> {
    QuestionExposureEntity saveAndFlush(QuestionExposureEntity exposure);

    Optional<QuestionExposureEntity> findByAccountIdAndQuestionVersionIdAndBattleId(
            UUID accountId, UUID questionVersionId, UUID battleId);

    List<QuestionExposureEntity> findByAccountIdOrderByExposedAtDesc(
            UUID accountId, Pageable pageable);
}
