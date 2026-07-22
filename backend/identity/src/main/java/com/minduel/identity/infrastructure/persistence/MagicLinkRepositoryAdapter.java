package com.minduel.identity.infrastructure.persistence;

import com.minduel.identity.domain.MagicLink;
import com.minduel.identity.domain.MagicLinkRepository;
import java.time.Instant;
import java.util.Optional;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class MagicLinkRepositoryAdapter implements MagicLinkRepository {
    private final SpringDataMagicLinkRepository magicLinks;

    MagicLinkRepositoryAdapter(SpringDataMagicLinkRepository magicLinks) {
        this.magicLinks = magicLinks;
    }

    @Override
    @Transactional
    public MagicLink issue(MagicLink magicLink) {
        MagicLinkEntity entity = new MagicLinkEntity(
                magicLink.id(),
                magicLink.emailLookupHash(),
                magicLink.emailCiphertext(),
                magicLink.tokenHash(),
                magicLink.requestedAt(),
                magicLink.expiresAt(),
                magicLink.requestIpHash(),
                magicLink.language());
        return toDomain(magicLinks.saveAndFlush(entity));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<MagicLink> findRedeemableByTokenHash(byte[] tokenHash, Instant now) {
        return magicLinks
                .findByTokenHashAndExpiresAtAfterAndRedeemedAtIsNull(tokenHash, now)
                .map(MagicLinkRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<MagicLink> findLatestActiveByEmailHash(byte[] emailLookupHash, Instant now) {
        return magicLinks
                .findFirstByEmailLookupHashAndExpiresAtAfterAndRedeemedAtIsNullOrderByRequestedAtDesc(
                        emailLookupHash, now)
                .map(MagicLinkRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional
    public boolean redeem(byte[] tokenHash, Instant redeemedAt) {
        return magicLinks.redeemIfActive(tokenHash, redeemedAt) == 1;
    }

    private static MagicLink toDomain(MagicLinkEntity entity) {
        return new MagicLink(
                entity.getId(),
                entity.getEmailLookupHash(),
                entity.getEmailCiphertext(),
                entity.getTokenHash(),
                entity.getRequestedAt(),
                entity.getExpiresAt(),
                Optional.ofNullable(entity.getRedeemedAt()),
                entity.getRequestIpHash(),
                entity.getLanguage());
    }
}
