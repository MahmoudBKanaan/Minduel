package com.minduel.progression.infrastructure.persistence;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

/** Internal persistence mechanism; domain callers use ProgressionIntegrityActionRepository. */
interface SpringDataProgressionIntegrityActionRepository
        extends Repository<ProgressionIntegrityActionEntity, UUID> {
    ProgressionIntegrityActionEntity saveAndFlush(ProgressionIntegrityActionEntity action);

    Optional<ProgressionIntegrityActionEntity> findById(UUID id);

    List<ProgressionIntegrityActionEntity> findByExperienceAwardIdOrderByCreatedAtDesc(UUID experienceAwardId);

    List<ProgressionIntegrityActionEntity> findByRequestedByOrderByCreatedAtDesc(UUID requestedBy);
}
