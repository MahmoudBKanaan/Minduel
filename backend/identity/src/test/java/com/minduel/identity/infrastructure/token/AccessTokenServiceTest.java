package com.minduel.identity.infrastructure.token;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.identity.infrastructure.token.AccessTokenService.AccessTokenClaims;
import com.minduel.identity.infrastructure.token.AccessTokenService.IssuedAccessToken;
import com.minduel.identity.infrastructure.token.AccessTokenService.TokenException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AccessTokenServiceTest {

    private static final Instant NOW = Instant.parse("2026-07-19T23:00:00Z");
    private AccessTokenService service;

    @BeforeEach
    void setUp() {
        byte[] key = new byte[32];
        for (int i = 0; i < key.length; i++) {
            key[i] = (byte) (i + 1);
        }
        service = new AccessTokenService(
                key,
                "https://api.minduel.app",
                "minduel-android",
                Duration.ofMinutes(10),
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void issuesShortLivedTokenWithRequiredClaims() {
        UUID accountId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        IssuedAccessToken issued = service.issue(accountId, sessionId, NOW);

        assertTrue(issued.token().startsWith("v1."));
        assertEquals(NOW.plus(Duration.ofMinutes(10)), issued.expiresAt());
        assertTrue(AccessTokenService.MAX_TTL.compareTo(Duration.ofMinutes(10)) <= 0);
        assertEquals(accountId, issued.accountId());
        assertEquals(sessionId, issued.sessionId());

        AccessTokenClaims claims = service.verify(issued.token());
        assertEquals(accountId, claims.accountId());
        assertEquals(sessionId, claims.sessionId());
        assertEquals("https://api.minduel.app", claims.issuer());
        assertEquals("minduel-android", claims.audience());
        assertEquals(issued.tokenId(), claims.tokenId());
        assertEquals(NOW.getEpochSecond(), claims.issuedAt().getEpochSecond());
        assertEquals(issued.expiresAt().getEpochSecond(), claims.expiresAt().getEpochSecond());
    }

    @Test
    void rejectsTamperedAndExpiredTokens() {
        IssuedAccessToken issued = service.issue(UUID.randomUUID(), UUID.randomUUID(), NOW);
        String tampered = issued.token().substring(0, issued.token().length() - 2) + "aa";
        assertThrows(TokenException.class, () -> service.verify(tampered));

        AccessTokenService expiredClock = new AccessTokenService(
                keyBytes(),
                "https://api.minduel.app",
                "minduel-android",
                Duration.ofMinutes(1),
                Clock.fixed(NOW.plus(Duration.ofMinutes(5)), ZoneOffset.UTC));
        IssuedAccessToken shortLived = new AccessTokenService(
                        keyBytes(),
                        "https://api.minduel.app",
                        "minduel-android",
                        Duration.ofMinutes(1),
                        Clock.fixed(NOW, ZoneOffset.UTC))
                .issue(UUID.randomUUID(), UUID.randomUUID(), NOW);
        assertThrows(TokenException.class, () -> expiredClock.verify(shortLived.token()));
    }

    @Test
    void eachTokenGetsUniqueId() {
        UUID accountId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        IssuedAccessToken a = service.issue(accountId, sessionId, NOW);
        IssuedAccessToken b = service.issue(accountId, sessionId, NOW);
        assertNotEquals(a.tokenId(), b.tokenId());
        assertNotEquals(a.token(), b.token());
    }

    @Test
    void rejectsTtlAboveProductionMaximumOfTenMinutes() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new AccessTokenService(
                        keyBytes(),
                        "https://api.minduel.app",
                        "minduel-android",
                        Duration.ofMinutes(11),
                        Clock.fixed(NOW, ZoneOffset.UTC)));
    }

    private static byte[] keyBytes() {
        byte[] key = new byte[32];
        for (int i = 0; i < key.length; i++) {
            key[i] = (byte) (i + 1);
        }
        return key;
    }
}
