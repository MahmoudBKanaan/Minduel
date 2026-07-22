package com.minduel.identity.domain;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ProviderIdentityTest {

    private static final Instant T0 = Instant.parse("2026-07-19T13:00:00Z");

    @Test
    void durableKeyIsIssuerAndSubjectNeverEmail() {
        ProviderIdentity identity =
                ProviderIdentity.bind(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        "https://accounts.example/oidc",
                        "sub-123",
                        Optional.of(new byte[] {1, 2, 3}),
                        true,
                        T0);

        assertEquals("https://accounts.example/oidc|sub-123", identity.durableIdentityKey());
        assertTrue(identity.hasEncryptedEmailClaim());
        assertTrue(identity.matches("https://accounts.example/oidc", "sub-123"));
        assertFalse(identity.matches("https://other.example", "sub-123"));
        assertFalse(identity.durableIdentityKey().contains("@"));
    }

    @Test
    void emailIsOptionalEncryptedClaimOnly() {
        ProviderIdentity withoutEmail =
                ProviderIdentity.bind(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        "issuer",
                        "subject",
                        Optional.empty(),
                        false,
                        T0);
        assertFalse(withoutEmail.hasEncryptedEmailClaim());

        byte[] cipher = new byte[] {9, 8, 7};
        ProviderIdentity withEmail = withoutEmail.withEmailClaim(cipher, true);
        assertTrue(withEmail.hasEncryptedEmailClaim());
        assertTrue(withEmail.emailVerified());
        assertArrayEquals(cipher, withEmail.emailCiphertext().orElseThrow());
        // Issuer/subject immutable across email claim updates
        assertEquals(withoutEmail.issuer(), withEmail.issuer());
        assertEquals(withoutEmail.subject(), withEmail.subject());
        assertEquals(withoutEmail.durableIdentityKey(), withEmail.durableIdentityKey());

        ProviderIdentity cleared = withEmail.withoutEmailClaim();
        assertFalse(cleared.hasEncryptedEmailClaim());
        assertFalse(cleared.emailVerified());
    }

    @Test
    void rejectsBlankIssuerSubjectAndEmailAsIssuer() {
        assertThrows(
                IllegalArgumentException.class,
                () -> ProviderIdentity.bind(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        " ",
                        "sub",
                        Optional.empty(),
                        false,
                        T0));
        assertThrows(
                IllegalArgumentException.class,
                () -> ProviderIdentity.bind(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        "issuer",
                        "",
                        Optional.empty(),
                        false,
                        T0));
        assertThrows(
                IllegalArgumentException.class,
                () -> ProviderIdentity.bind(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        "email:user@example.com",
                        "sub",
                        Optional.empty(),
                        false,
                        T0));
        assertThrows(
                IllegalArgumentException.class,
                () -> ProviderIdentity.bind(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        "issuer",
                        "sub",
                        Optional.of(new byte[0]),
                        false,
                        T0));
    }

    @Test
    void identityProviderAliasRoundTrips() {
        ProviderIdentity identity =
                ProviderIdentity.bind(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        "issuer",
                        "subject",
                        Optional.of(new byte[] {1}),
                        true,
                        T0);
        IdentityProvider alias = IdentityProvider.from(identity);
        assertEquals(identity.issuer(), alias.issuer());
        assertEquals(identity.subject(), alias.subject());
        assertEquals(identity.durableIdentityKey(), alias.asProviderIdentity().durableIdentityKey());
    }
}
