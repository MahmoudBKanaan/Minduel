package com.minduel.assessment.infrastructure.persistence;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Internal storage mechanism; domain callers use ConsistencyPairRepository. */
interface SpringDataConsistencyPairRepository extends Repository<ConsistencyPairEntity, UUID> {
    ConsistencyPairEntity saveAndFlush(ConsistencyPairEntity pair);

    List<ConsistencyPairEntity> findByAssessmentVersionIdOrderByIdAsc(UUID assessmentVersionId);

    @Query("""
            SELECT pair
              FROM ConsistencyPairEntity pair
             WHERE pair.assessmentVersionId = :versionId
               AND (pair.firstItemId = :itemId OR pair.secondItemId = :itemId)
             ORDER BY pair.id
            """)
    List<ConsistencyPairEntity> findByVersionAndEitherItem(
            @Param("versionId") UUID versionId, @Param("itemId") UUID itemId);
}
