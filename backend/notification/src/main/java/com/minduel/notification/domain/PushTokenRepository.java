package com.minduel.notification.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PushTokenRepository {
    PushToken register(PushToken token);

    Optional<PushToken> findById(UUID id);

    Optional<PushToken> findByProviderAndLookupHash(String provider, byte[] tokenLookupHash);

    List<PushToken> findActiveByAccount(UUID accountId);

    List<PushToken> findActiveByDevice(UUID deviceId);

    /**
     * Conditionally marks a still-active token used. Returns true only when one active row was updated.
     */
    boolean touch(UUID id, Instant lastUsedAt);

    /**
     * Conditionally invalidates a still-active token. Returns true only when one active row was updated.
     */
    boolean invalidate(UUID id, Instant invalidatedAt);
}
