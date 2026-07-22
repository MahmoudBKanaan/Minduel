package com.minduel.battle.infrastructure.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Internal persistence mechanism; domain callers use PeerScoreRepository. */
interface SpringDataPeerScoreRepository extends Repository<PeerScoreEntity, UUID> {
    PeerScoreEntity saveAndFlush(PeerScoreEntity score);

    Optional<PeerScoreEntity> findByClientCommandId(UUID clientCommandId);

    Optional<PeerScoreEntity> findByBattleIdAndBattleRoundIdAndScorerParticipantId(
            UUID battleId, UUID battleRoundId, UUID scorerParticipantId);

    List<PeerScoreEntity> findByRecipientParticipantIdAndBattleRoundIdOrderBySubmittedAtAsc(
            UUID recipientParticipantId, UUID battleRoundId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            UPDATE minduel.peer_score
               SET revealed_at = :revealedAt
             WHERE id = :id
               AND revealed_at IS NULL
               AND :revealedAt >= locked_at
            """, nativeQuery = true)
    int revealIfHidden(@Param("id") UUID id, @Param("revealedAt") Instant revealedAt);
}
