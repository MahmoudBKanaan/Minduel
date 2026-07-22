package com.minduel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.common.id.UuidV7;
import com.minduel.common.outbox.OutboxEvent;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class OutboxEventTest {

    @Test
    void createsImmutableEventWithAggregateTypeSchemaAndAvailability() {
        Instant created = Instant.parse("2026-07-18T12:00:00Z");
        Instant available = created.plusSeconds(5);
        UUID aggregateId = UuidV7.newId();
        Map<String, Object> payload = Map.of("battleId", aggregateId.toString(), "result", "WIN");

        OutboxEvent event = OutboxEvent.create(
                "battle", aggregateId, "battle.result.ready", 1, payload, created, available);

        assertEquals("battle", event.aggregateType());
        assertEquals(aggregateId, event.aggregateId());
        assertEquals("battle:" + aggregateId, event.aggregate());
        assertEquals("battle.result.ready", event.eventType());
        assertEquals(1, event.schemaVersion());
        assertEquals(payload, event.safePayload());
        assertEquals(created, event.createdAt());
        assertEquals(available, event.availableAt());
        assertThrows(UnsupportedOperationException.class, () -> event.safePayload().put("x", "y"));
    }

    @Test
    void payloadSizeLimitIsEnforced() {
        Map<String, Object> huge = new LinkedHashMap<>();
        huge.put("blob", "x".repeat(OutboxEvent.MAX_PAYLOAD_BYTES + 100));
        Instant now = Instant.parse("2026-07-18T00:00:00Z");
        assertThrows(
                IllegalArgumentException.class,
                () -> OutboxEvent.create(
                        "battle",
                        UuidV7.newId(),
                        "battle.state",
                        1,
                        huge,
                        now,
                        now));
        assertThrows(IllegalArgumentException.class, () -> OutboxEvent.assertPayloadSafe(huge));
    }

    @Test
    void prohibitedFieldScannerRejectsSensitiveKeysNestedAndAliased() {
        Instant now = Instant.parse("2026-07-18T00:00:00Z");
        UUID aggregateId = UuidV7.newId();

        assertThrows(
                IllegalArgumentException.class,
                () -> OutboxEvent.create(
                        "account",
                        aggregateId,
                        "account.updated",
                        1,
                        Map.of("email", "user@example.com"),
                        now,
                        now));

        assertThrows(
                IllegalArgumentException.class,
                () -> OutboxEvent.create(
                        "account",
                        aggregateId,
                        "account.updated",
                        1,
                        Map.of("access_token", "secret"),
                        now,
                        now));

        assertThrows(
                IllegalArgumentException.class,
                () -> OutboxEvent.create(
                        "battle",
                        aggregateId,
                        "battle.snapshot",
                        1,
                        Map.of("nested", Map.of("password", "x")),
                        now,
                        now));

        assertThrows(
                IllegalArgumentException.class,
                () -> OutboxEvent.create(
                        "battle",
                        aggregateId,
                        "battle.snapshot",
                        1,
                        Map.of("items", List.of(Map.of("rawVector", List.of(1, 2, 3)))),
                        now,
                        now));

        // Safe payload is accepted.
        OutboxEvent ok = OutboxEvent.create(
                "battle",
                aggregateId,
                "battle.result.ready",
                2,
                Map.of("battleId", aggregateId.toString(), "winnerAccountId", UuidV7.newId().toString()),
                now,
                now);
        assertTrue(ok.safePayload().containsKey("battleId"));
        assertEquals(2, ok.schemaVersion());
    }

    @Test
    void availabilityCannotPrecedeCreatedAt() {
        Instant created = Instant.parse("2026-07-18T12:00:00Z");
        assertThrows(
                IllegalArgumentException.class,
                () -> new OutboxEvent(
                        UuidV7.newId(),
                        "battle",
                        UuidV7.newId(),
                        "battle.result.ready",
                        1,
                        Map.of("ok", true),
                        created,
                        created.minusSeconds(1)));
    }
}
