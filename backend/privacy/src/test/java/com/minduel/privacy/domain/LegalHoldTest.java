package com.minduel.privacy.domain;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class LegalHoldTest {
    private static final Instant NOW = Instant.parse("2026-07-26T12:00:00Z");

    @Test
    void acceptsScopedTimeBoundReviewedHold() {
        assertDoesNotThrow(() -> new LegalHold(
                UUID.randomUUID(),
                Set.of("account:case-subject", "report:CASE-42"),
                "court-order:42",
                NOW,
                NOW.plusSeconds(180L * 86400),
                NOW.plusSeconds(30L * 86400),
                UUID.randomUUID(),
                NOW));
    }

    @Test
    void rejectsGlobalIndefiniteOrUnreviewedHold() {
        UUID actor = UUID.randomUUID();
        assertThrows(
                IllegalArgumentException.class,
                () -> new LegalHold(
                        UUID.randomUUID(),
                        Set.of("GLOBAL"),
                        "authority",
                        NOW,
                        NOW.plusSeconds(86400),
                        NOW.plusSeconds(3600),
                        actor,
                        NOW));
        assertThrows(
                IllegalArgumentException.class,
                () -> new LegalHold(
                        UUID.randomUUID(),
                        Set.of("account:one"),
                        "authority",
                        NOW,
                        NOW.plusSeconds(400L * 86400),
                        NOW.plusSeconds(30L * 86400),
                        actor,
                        NOW));
        assertThrows(
                IllegalArgumentException.class,
                () -> new LegalHold(
                        UUID.randomUUID(),
                        Set.of("account:one"),
                        "authority",
                        NOW,
                        NOW.plusSeconds(180L * 86400),
                        NOW.plusSeconds(91L * 86400),
                        actor,
                        NOW));
    }
}
