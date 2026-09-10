package com.minduel.notification.infrastructure.persistence;

import com.minduel.notification.domain.PushToken;
import com.minduel.notification.domain.PushTokenRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class PushTokenRepositoryAdapter implements PushTokenRepository {
    private final SpringDataPushTokenRepository tokens;

    PushTokenRepositoryAdapter(SpringDataPushTokenRepository tokens) {
        this.tokens = tokens;
    }

    @Override
    @Transactional
    public PushToken register(PushToken token) {
        return toDomain(tokens.saveAndFlush(new PushTokenEntity(
                token.id(),
                token.accountId(),
                token.deviceId(),
                token.provider(),
                token.tokenCiphertext(),
                token.tokenLookupHash(),
                token.appVersion(),
                token.createdAt(),
                token.lastUsedAt(),
                token.invalidatedAt())));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<PushToken> findById(UUID id) {
        return tokens.findById(id).map(PushTokenRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<PushToken> findByProviderAndLookupHash(String provider, byte[] tokenLookupHash) {
        return tokens.findByProviderAndTokenLookupHash(provider, tokenLookupHash)
                .map(PushTokenRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<PushToken> findActiveByAccount(UUID accountId) {
        return tokens.findActiveByAccount(accountId).stream()
                .map(PushTokenRepositoryAdapter::toDomain)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<PushToken> findActiveByDevice(UUID deviceId) {
        return tokens.findActiveByDevice(deviceId).stream()
                .map(PushTokenRepositoryAdapter::toDomain)
                .toList();
    }

    @Override
    @Transactional
    public boolean touch(UUID id, Instant lastUsedAt) {
        return tokens.touchIfActive(id, lastUsedAt) == 1;
    }

    @Override
    @Transactional
    public boolean invalidate(UUID id, Instant invalidatedAt) {
        return tokens.invalidateIfActive(id, invalidatedAt) == 1;
    }

    private static PushToken toDomain(PushTokenEntity entity) {
        return new PushToken(
                java.util.Objects.requireNonNull(entity.getId(), "id"),
                entity.getAccountId(),
                entity.getDeviceId(),
                entity.getProvider(),
                entity.getTokenCiphertext(),
                entity.getTokenLookupHash(),
                entity.getAppVersion(),
                entity.getCreatedAt(),
                entity.getLastUsedAt(),
                entity.getInvalidatedAt());
    }
}
