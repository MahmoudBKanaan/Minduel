package com.minduel.identity.infrastructure.persistence;

import com.minduel.identity.domain.IdentityProvider;
import com.minduel.identity.domain.IdentityProviderRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class IdentityProviderRepositoryAdapter implements IdentityProviderRepository {
    private final SpringDataIdentityProviderRepository providers;

    IdentityProviderRepositoryAdapter(SpringDataIdentityProviderRepository providers) {
        this.providers = providers;
    }

    @Override
    @Transactional
    public IdentityProvider link(IdentityProvider provider) {
        IdentityProviderEntity entity = new IdentityProviderEntity(
                provider.id(),
                provider.accountId(),
                provider.issuer(),
                provider.subject(),
                provider.emailCiphertext().orElse(null),
                provider.emailVerified(),
                provider.createdAt());
        return toDomain(providers.saveAndFlush(entity));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<IdentityProvider> findByIssuerAndSubject(String issuer, String subject) {
        return providers.findByIssuerAndSubject(issuer, subject)
                .map(IdentityProviderRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<IdentityProvider> findByAccountId(UUID accountId) {
        return providers.findByAccountIdOrderByCreatedAtAsc(accountId).stream()
                .map(IdentityProviderRepositoryAdapter::toDomain)
                .toList();
    }

    private static IdentityProvider toDomain(IdentityProviderEntity entity) {
        return new IdentityProvider(
                entity.getId(),
                entity.getAccountId(),
                entity.getIssuer(),
                entity.getSubject(),
                Optional.ofNullable(entity.getEmailCiphertext()),
                entity.isEmailVerified(),
                entity.getCreatedAt());
    }
}
