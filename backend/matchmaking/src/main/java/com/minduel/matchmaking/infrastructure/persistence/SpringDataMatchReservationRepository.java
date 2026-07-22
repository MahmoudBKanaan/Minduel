package com.minduel.matchmaking.infrastructure.persistence;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Internal storage mechanism; domain callers use MatchReservationRepository. */
interface SpringDataMatchReservationRepository extends Repository<MatchReservationEntity, UUID> {
    MatchReservationEntity saveAndFlush(MatchReservationEntity reservation);

    Optional<MatchReservationEntity> findById(UUID id);

    @Query(value = """
            SELECT reservation.*
              FROM minduel.match_reservation reservation
             WHERE (reservation.account_a_id = :accountId OR reservation.account_b_id = :accountId)
               AND reservation.state IN ('RESERVED', 'ACCEPTED')
               AND reservation.expires_at > :now
             ORDER BY reservation.expires_at DESC
             LIMIT 1
            """, nativeQuery = true)
    Optional<MatchReservationEntity> findActiveForAccount(
            @Param("accountId") UUID accountId, @Param("now") Instant now);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            UPDATE minduel.match_reservation
               SET account_a_decision = CASE WHEN account_a_id = :accountId
                       THEN :decision ELSE account_a_decision END,
                   account_b_decision = CASE WHEN account_b_id = :accountId
                       THEN :decision ELSE account_b_decision END,
                   state = CASE
                       WHEN :decision = 'DECLINE' THEN 'RELEASED'
                       WHEN (account_a_id = :accountId AND account_b_decision = 'ACCEPT')
                         OR (account_b_id = :accountId AND account_a_decision = 'ACCEPT')
                           THEN 'ACCEPTED'
                       ELSE state
                   END,
                   lease_version = lease_version + 1
             WHERE id = :id
               AND lease_version = :expectedLeaseVersion
               AND state = 'RESERVED'
               AND expires_at > :decidedAt
               AND :accountId IN (account_a_id, account_b_id)
               AND :decision IN ('ACCEPT', 'DECLINE')
            """, nativeQuery = true)
    int recordDecisionIfCurrent(
            @Param("id") UUID id,
            @Param("accountId") UUID accountId,
            @Param("decision") String decision,
            @Param("expectedLeaseVersion") long expectedLeaseVersion,
            @Param("decidedAt") Instant decidedAt);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            UPDATE minduel.match_reservation
               SET state = 'EXPIRED', lease_version = lease_version + 1
             WHERE state IN ('RESERVED', 'ACCEPTED')
               AND expires_at <= :now
            """, nativeQuery = true)
    int expireDue(@Param("now") Instant now);
}
