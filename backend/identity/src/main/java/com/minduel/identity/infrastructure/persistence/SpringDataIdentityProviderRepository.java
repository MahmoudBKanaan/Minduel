package com.minduel.identity.infrastructure.persistence;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

/** Internal Spring Data mechanism; domain callers use IdentityProviderRepository. */
interface SpringDataIdentityProviderRepository extends Repository<IdentityProviderEntity, UUID> {
    Optional<IdentityProviderEntity> findByIssuerAndSubject(String issuer, String subject);

    List<IdentityProviderEntity> findByAccountIdOrderByCreatedAtAsc(UUID accountId);

    IdentityProviderEntity saveAndFlush(IdentityProviderEntity provider);
}
