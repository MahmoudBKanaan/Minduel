package com.minduel.identity.domain;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Persistence-facing alias for {@link ProviderIdentity}. Prefer {@link ProviderIdentity} in new
 * domain code; issuer+subject remain the durable key and email is never the identity key.
 */
public record IdentityProvider(
        UUID id,
        UUID accountId,
        String issuer,
        String subject,
        Optional<byte[]> emailCiphertext,
        boolean emailVerified,
        Instant createdAt) {
    public IdentityProvider {
        // Delegate validation to ProviderIdentity.
        ProviderIdentity validated =
                new ProviderIdentity(
                        id, accountId, issuer, subject, emailCiphertext, emailVerified, createdAt);
        id = validated.id();
        accountId = validated.accountId();
        issuer = validated.issuer();
        subject = validated.subject();
        emailCiphertext = validated.emailCiphertext();
        emailVerified = validated.emailVerified();
        createdAt = validated.createdAt();
    }

    public ProviderIdentity asProviderIdentity() {
        return new ProviderIdentity(
                id, accountId, issuer, subject, emailCiphertext, emailVerified, createdAt);
    }

    public static IdentityProvider from(ProviderIdentity identity) {
        return new IdentityProvider(
                identity.id(),
                identity.accountId(),
                identity.issuer(),
                identity.subject(),
                identity.emailCiphertext(),
                identity.emailVerified(),
                identity.createdAt());
    }
}
