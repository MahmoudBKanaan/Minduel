package com.minduel.battle.api.ws.event;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

final class QueueJoinedEventSchemaTest {
    private final JsonMapper mapper = JsonMapper.builder()
            .findAndAddModules()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .build();

    @Test
    void validatesSharedGoldenPayload() throws Exception {
        String json = Files.readString(findFixture());
        QueueJoinedEvent event = mapper.readValue(json, QueueJoinedEvent.class);
        assertEquals(QueueJoinedEvent.Type.QUEUE_JOINED, event.type());
        assertEquals(QueueJoinedEvent.Status.WAITING, event.payload().status());
        assertForbiddenFieldsAbsent(json);
    }

    @Test
    void participantProjectionDropsUnauthorisedInternalFields() throws Exception {
        UUID accountId = UUID.randomUUID();
        ParticipantQueueJoinedProjectionMapper.InternalQueueJoined source =
                new ParticipantQueueJoinedProjectionMapper.InternalQueueJoined(
                        "1.0",
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        0,
                        OffsetDateTime.parse("2026-07-19T00:00:00Z"),
                        UUID.randomUUID(),
                        accountId,
                        UUID.randomUUID(),
                        QueueJoinedEvent.Mode.RANDOM,
                        "en:random:safe-default",
                        OffsetDateTime.parse("2026-07-19T00:00:00Z"),
                        400,
                        List.of(0.25, -0.25),
                        9,
                        Map.of("email", "private@example.invalid"),
                        "private note");
        QueueJoinedEvent event = new ParticipantQueueJoinedProjectionMapper()
                .map(source, new ParticipantQueueJoinedProjectionMapper.Recipient(accountId));
        assertForbiddenFieldsAbsent(mapper.writeValueAsString(event));
    }

    @Test
    void rejectsProjectionToAnotherParticipant() {
        ParticipantQueueJoinedProjectionMapper.InternalQueueJoined source =
                new ParticipantQueueJoinedProjectionMapper.InternalQueueJoined(
                        "1.0",
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        0,
                        OffsetDateTime.now(),
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        QueueJoinedEvent.Mode.RANDOM,
                        "en:random:safe-default",
                        OffsetDateTime.now(),
                        1,
                        List.of(),
                        0,
                        Map.of(),
                        null);
        assertThrows(SecurityException.class, () -> new ParticipantQueueJoinedProjectionMapper()
                .map(source, new ParticipantQueueJoinedProjectionMapper.Recipient(UUID.randomUUID())));
    }

    private void assertForbiddenFieldsAbsent(String json) {
        for (String field : List.of("vector", "strikeTotal", "privateIdentity", "reportNotes", "rawQueueSize")) {
            assertFalse(json.contains("\"" + field + "\""), field + " must be absent");
        }
    }

    private Path findFixture() {
        Path directory = Path.of(System.getProperty("user.dir")).toAbsolutePath();
        for (int depth = 0; depth < 6; depth++) {
            Path candidate = directory.resolve("contracts/websocket/examples/queue-joined.json");
            if (Files.exists(candidate)) return candidate;
            if (directory.getParent() != null) directory = directory.getParent();
        }
        throw new IllegalStateException("Shared queue-joined golden fixture not found");
    }
}
