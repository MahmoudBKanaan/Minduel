package com.minduel.profile.infrastructure.persistence;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Internal persistence mechanism; domain callers use BlockEdgeRepository. */
interface SpringDataBlockEdgeRepository extends Repository<BlockEdgeEntity, UUID> {
    BlockEdgeEntity saveAndFlush(BlockEdgeEntity edge);

    java.util.Optional<BlockEdgeEntity> findById(UUID edgeId);

    List<BlockEdgeEntity> findByBlockerAccountIdAndRemovedAtIsNullOrderByCreatedAtDesc(UUID blockerAccountId);

    @Query("""
            SELECT CASE WHEN COUNT(edge) > 0 THEN true ELSE false END
              FROM BlockEdgeEntity edge
             WHERE edge.removedAt IS NULL
               AND ((edge.blockerAccountId = :first AND edge.blockedAccountId = :second)
                 OR (edge.blockerAccountId = :second AND edge.blockedAccountId = :first))
            """)
    boolean existsActiveBetween(@Param("first") UUID first, @Param("second") UUID second);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            UPDATE minduel.block_edge
               SET removed_at = :removedAt
             WHERE id = :edgeId
               AND blocker_account_id = :blockerAccountId
               AND removed_at IS NULL
            """, nativeQuery = true)
    int removeOwnedActive(
            @Param("edgeId") UUID edgeId,
            @Param("blockerAccountId") UUID blockerAccountId,
            @Param("removedAt") Instant removedAt);
}
