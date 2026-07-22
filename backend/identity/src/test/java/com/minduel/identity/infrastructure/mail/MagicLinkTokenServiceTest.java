package com.minduel.identity.infrastructure.mail;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.identity.infrastructure.mail.MagicLinkTokenService.IssuedMagicLink;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class MagicLinkTokenServiceTest {

    private static final Instant NOW = Instant.parse("2026-07-20T00:00:00Z");
    private MagicLinkTokenService service;

    @BeforeEach
    void setUp() {
        byte[] key = new byte[32];
        for (int i = 0; i < key.length; i++) {
            key[i] = (byte) (i + 3);
        }
        service = new MagicLinkTokenService(
                key,
                Set.of("minduel"),
                Set.of("auth"),
                "/magic-link",
                Duration.ofMinutes(15),
                Clock.fixed(NOW, ZoneOffset.UTC),
                new java.security.SecureRandom());
    }

    @Test
    void generates256BitTokenAllowListedLinkAndExpiry() {
        IssuedMagicLink issued = service.issue("en", "redirect-nonce_1");
        byte[] decoded = Base64.getUrlDecoder().decode(issued.token());
        assertEquals(32, decoded.length);
        assertEquals(NOW.plus(Duration.ofMinutes(15)), issued.expiresAt());
        assertEquals(NOW, issued.issuedAt());
        assertTrue(service.matches(issued.token(), issued.tokenHash()));

        URI link = URI.create(issued.appLink());
        assertEquals("minduel", link.getScheme());
        assertEquals("auth", link.getHost());
        assertEquals("/magic-link", link.getPath());
        assertTrue(issued.appLink().contains("token="));
        assertTrue(issued.appLink().contains("lang=en"));
        assertTrue(issued.appLink().contains("nonce=redirect-nonce_1"));
    }

    @Test
    void expiryDetectionAndPolicyValidation() {
        IssuedMagicLink issued = service.issue("ar", "n1");
        assertFalse(service.isExpired(issued.expiresAt().minusSeconds(1)));
        MagicLinkTokenService later = new MagicLinkTokenService(
                keyBytes(),
                Set.of("minduel"),
                Set.of("auth"),
                "/magic-link",
                Duration.ofMinutes(15),
                Clock.fixed(NOW.plus(Duration.ofMinutes(16)), ZoneOffset.UTC),
                new java.security.SecureRandom());
        assertTrue(later.isExpired(issued.expiresAt()));

        assertThrows(IllegalArgumentException.class, () -> service.issue("fr", "n1"));
        assertThrows(IllegalArgumentException.class, () -> service.issue("en", "bad nonce!"));
    }

    @Test
    void buildAppLinkRejectsNonAllowListedConstruction() {
        // Path traversal not allowed in constructor
        assertThrows(
                IllegalArgumentException.class,
                () -> new MagicLinkTokenService(
                        keyBytes(),
                        Set.of("minduel"),
                        Set.of("auth"),
                        "../evil",
                        Duration.ofMinutes(5),
                        Clock.systemUTC(),
                        new java.security.SecureRandom()));
    }

    private static byte[] keyBytes() {
        byte[] key = new byte[32];
        for (int i = 0; i < key.length; i++) {
            key[i] = (byte) (i + 3);
        }
        return key;
    }
}
