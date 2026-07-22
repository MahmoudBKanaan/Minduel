package com.minduel.identity.infrastructure.persistence;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Internal magic-link persistence mechanism; domain callers use MagicLinkRepository. */
interface SpringDataMagicLinkRepository extends Repository<MagicLinkEntity, UUID> {
    MagicLinkEntity saveAndFlush(MagicLinkEntity magicLink);

    Optional<MagicLinkEntity> findByTokenHashAndExpiresAtAfterAndRedeemedAtIsNull(byte[] tokenHash, Instant now);

    Optional<MagicLinkEntity> findFirstByEmailLookupHashAndExpiresAtAfterAndRedeemedAtIsNullOrderByRequestedAtDesc(
            byte[] emailLookupHash, Instant now);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            UPDATE minduel.magic_link
               SET redeemed_at = :redeemedAt
             WHERE token_hash = :tokenHash
               AND redeemed_at IS NULL
               AND requested_at <= :redeemedAt
               AND expires_at >= :redeemedAt
            """, nativeQuery = true)
    int redeemIfActive(@Param("tokenHash") byte[] tokenHash, @Param("redeemedAt") Instant redeemedAt);
}
