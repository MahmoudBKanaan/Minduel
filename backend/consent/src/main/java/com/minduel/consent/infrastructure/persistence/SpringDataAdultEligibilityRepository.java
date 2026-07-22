package com.minduel.consent.infrastructure.persistence;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Internal eligibility persistence mechanism; domain callers use AdultEligibilityRepository. */
interface SpringDataAdultEligibilityRepository extends Repository<AdultEligibilityEntity, UUID> {
    AdultEligibilityEntity saveAndFlush(AdultEligibilityEntity eligibility);

    Optional<AdultEligibilityEntity> findByAccountId(UUID accountId);

    @Query(value = """
            SELECT EXISTS (
                SELECT 1
                  FROM minduel.adult_eligibility
                 WHERE account_id = :accountId
                   AND eligible = true
                   AND verified_at <= :at
                   AND (expires_at IS NULL OR expires_at > :at)
            )
            """, nativeQuery = true)
    boolean isEligibleAt(@Param("accountId") UUID accountId, @Param("at") Instant at);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            UPDATE minduel.adult_eligibility
               SET eligible = :eligible,
                   method = :method,
                   verified_at = :verifiedAt,
                   expires_at = :expiresAt,
                   evidence_reference = :evidenceReference
             WHERE account_id = :accountId
               AND verified_at < :verifiedAt
            """, nativeQuery = true)
    int replaceIfVerificationIsNewer(
            @Param("accountId") UUID accountId,
            @Param("eligible") boolean eligible,
            @Param("method") String method,
            @Param("verifiedAt") Instant verifiedAt,
            @Param("expiresAt") Instant expiresAt,
            @Param("evidenceReference") String evidenceReference);
}
