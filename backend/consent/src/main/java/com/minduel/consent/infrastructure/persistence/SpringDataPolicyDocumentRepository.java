package com.minduel.consent.infrastructure.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Internal policy persistence mechanism; domain callers use PolicyDocumentRepository. */
interface SpringDataPolicyDocumentRepository extends Repository<PolicyDocumentEntity, UUID> {
    PolicyDocumentEntity saveAndFlush(PolicyDocumentEntity document);

    Optional<PolicyDocumentEntity> findByPolicyTypeAndVersion(String policyType, String version);

    List<PolicyDocumentEntity> findByLifecycleAndEffectiveAtLessThanEqualOrderByEffectiveAtDesc(
            String lifecycle, Instant at);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            UPDATE minduel.policy_document
               SET lifecycle = 'APPROVED', approved_by = :approverId
             WHERE id = :documentId
               AND lifecycle = 'DRAFT'
               AND created_by <> :approverId
               AND approved_by IS NULL
            """, nativeQuery = true)
    int approveDraft(@Param("documentId") UUID documentId, @Param("approverId") UUID approverId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            UPDATE minduel.policy_document
               SET lifecycle = 'PUBLISHED',
                   published_at = :publishedAt,
                   effective_at = :effectiveAt
             WHERE id = :documentId
               AND lifecycle = 'APPROVED'
               AND approved_by IS NOT NULL
               AND :effectiveAt >= :publishedAt
            """, nativeQuery = true)
    int publishApproved(
            @Param("documentId") UUID documentId,
            @Param("publishedAt") Instant publishedAt,
            @Param("effectiveAt") Instant effectiveAt);
}
