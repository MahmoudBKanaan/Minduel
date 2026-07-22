package com.minduel.identity.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface IdentityProviderRepository {
    IdentityProvider link(IdentityProvider provider);

    Optional<IdentityProvider> findByIssuerAndSubject(String issuer, String subject);

    List<IdentityProvider> findByAccountId(UUID accountId);
}
