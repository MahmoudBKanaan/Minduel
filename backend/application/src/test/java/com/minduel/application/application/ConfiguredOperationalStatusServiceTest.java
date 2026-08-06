package com.minduel.application.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;

final class ConfiguredOperationalStatusServiceTest {
    @Test
    void returnsConfiguredProtocolAndDeterministicServerTime() {
        Instant instant = Instant.parse("2026-08-06T12:00:00Z");
        ConfiguredOperationalStatusService service =
                new ConfiguredOperationalStatusService("2", false, Clock.fixed(instant, ZoneOffset.UTC));

        OperationalStatusResult result = service.get(
                new GetOperationalStatusQuery("1"),
                new ActorContext(UUID.randomUUID(), "127.0.0.1"));

        assertFalse(result.maintenanceMode());
        assertEquals("2", result.minimumProtocolVersion());
        assertEquals(instant, result.serverTime().toInstant());
        assertEquals("status.operational", result.messageKey());
    }
}
