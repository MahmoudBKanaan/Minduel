package com.minduel.safety.infrastructure.persistence;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Internal persistence mechanism; domain callers use ReportRepository. */
interface SpringDataReportRepository extends Repository<ReportEntity, UUID> {
    ReportEntity saveAndFlush(ReportEntity report);

    Optional<ReportEntity> findById(UUID id);

    List<ReportEntity> findByTargetAccountIdOrderByCreatedAtDesc(UUID targetAccountId);

    List<ReportEntity> findByStatusAndSeverityOrderByCreatedAtAsc(String status, String severity);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            UPDATE minduel.report
               SET status = :nextStatus,
                   severity = :severity
             WHERE id = :id
               AND status = :expectedStatus
               AND :nextStatus IN ('SUBMITTED', 'TRIAGED', 'INVESTIGATING', 'RESOLVED', 'DISMISSED')
               AND :severity IN ('LOW', 'MEDIUM', 'HIGH', 'CRITICAL')
            """, nativeQuery = true)
    int transitionIfCurrent(
            @Param("id") UUID id,
            @Param("expectedStatus") String expectedStatus,
            @Param("nextStatus") String nextStatus,
            @Param("severity") String severity);
}
