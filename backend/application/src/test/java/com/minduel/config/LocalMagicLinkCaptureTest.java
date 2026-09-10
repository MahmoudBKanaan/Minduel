package com.minduel.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class LocalMagicLinkCaptureTest {
    private static final Instant NOW = Instant.parse("2026-09-10T10:00:00Z");

    @Test
    void returnsMatchingTokenOnlyOnceAndCanonicalizesEmail() {
        LocalMagicLinkCapture capture =
                new LocalMagicLinkCapture(Clock.fixed(NOW, ZoneOffset.UTC), Duration.ofMinutes(10));
        capture.record("Person@Example.com", "nonce-0123456789", "secret-token");

        assertTrue(capture.take("wrong@example.com", "nonce-0123456789").isEmpty());
        assertEquals(
                "secret-token",
                capture.take(" person@example.com ", "nonce-0123456789").orElseThrow());
        assertTrue(capture.take("person@example.com", "nonce-0123456789").isEmpty());
    }

    @Test
    void rejectsExpiredToken() {
        LocalMagicLinkCapture capture = new LocalMagicLinkCapture(Clock.fixed(NOW, ZoneOffset.UTC), Duration.ZERO);
        capture.record("person@example.com", "nonce-0123456789", "secret-token");

        assertTrue(capture.take("person@example.com", "nonce-0123456789").isEmpty());
    }
}
