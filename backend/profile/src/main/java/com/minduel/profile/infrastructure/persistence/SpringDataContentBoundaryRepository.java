package com.minduel.profile.infrastructure.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Internal safety-preference persistence mechanism; domain callers use ContentBoundaryRepository. */
interface SpringDataContentBoundaryRepository extends Repository<ContentBoundaryEntity, UUID> {
    ContentBoundaryEntity saveAndFlush(ContentBoundaryEntity boundary);

    Optional<ContentBoundaryEntity> findByAccountIdAndBoundaryCode(UUID accountId, String boundaryCode);

    List<ContentBoundaryEntity> findByAccountIdAndExcludedTrueOrderByBoundaryCodeAsc(UUID accountId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            UPDATE minduel.content_boundary
               SET excluded = :excluded,
                   updated_at = CURRENT_TIMESTAMP
             WHERE id = :boundaryId
               AND account_id = :accountId
               AND updated_at = :expectedUpdatedAt
            """, nativeQuery = true)
    int updateExclusionIfCurrent(
            @Param("boundaryId") UUID boundaryId,
            @Param("accountId") UUID accountId,
            @Param("expectedUpdatedAt") Instant expectedUpdatedAt,
            @Param("excluded") boolean excluded);
}
