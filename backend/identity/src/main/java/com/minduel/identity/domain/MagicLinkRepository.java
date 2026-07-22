package com.minduel.identity.domain;

import java.time.Instant;
import java.util.Optional;

public interface MagicLinkRepository {
    MagicLink issue(MagicLink magicLink);

    Optional<MagicLink> findRedeemableByTokenHash(byte[] tokenHash, Instant now);

    Optional<MagicLink> findLatestActiveByEmailHash(byte[] emailLookupHash, Instant now);

    boolean redeem(byte[] tokenHash, Instant redeemedAt);
}
