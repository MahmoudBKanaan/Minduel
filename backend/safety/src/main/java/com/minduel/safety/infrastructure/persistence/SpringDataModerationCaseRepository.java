package com.minduel.safety.infrastructure.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Internal persistence mechanism; domain callers use ModerationCaseRepository. */
interface SpringDataModerationCaseRepository extends Repository<ModerationCaseEntity, UUID> {
    ModerationCaseEntity saveAndFlush(ModerationCaseEntity moderationCase);

    Optional<ModerationCaseEntity> findById(UUID id);

    Optional<ModerationCaseEntity> findByPrimaryReportId(UUID primaryReportId);

    List<ModerationCaseEntity> findByStateAndPriorityOrderByDueAtAsc(String state, String priority);

    List<ModerationCaseEntity> findByAssignedToAndStateOrderByDueAtAsc(UUID assignedTo, String state);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            UPDATE minduel.moderation_case
               SET state = :nextState,
                   priority = :priority,
                   assigned_to = :assignedTo,
                   due_at = :dueAt,
                   closed_at = :closedAt,
                   version = version + 1
             WHERE id = :id
               AND version = :expectedVersion
               AND state = :expectedState
               AND :priority IN ('LOW', 'MEDIUM', 'HIGH', 'CRITICAL')
               AND :dueAt >= opened_at
            """, nativeQuery = true)
    int transitionIfCurrent(
            @Param("id") UUID id,
            @Param("expectedVersion") long expectedVersion,
            @Param("expectedState") String expectedState,
            @Param("nextState") String nextState,
            @Param("priority") String priority,
            @Param("assignedTo") UUID assignedTo,
            @Param("dueAt") Instant dueAt,
            @Param("closedAt") Instant closedAt);
}
