package com.minduel.battle.api.ws.event;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

final class MediaGrantReadyEventSchemaTest {
    private final JsonMapper mapper = JsonMapper.builder()
            .findAndAddModules()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .build();

    @Test
    void validatesSharedGoldenPayload() throws Exception {
        String json = Files.readString(findFixture());
        MediaGrantReadyEvent event = mapper.readValue(json, MediaGrantReadyEvent.class);
        assertEquals(MediaGrantReadyEvent.Type.MEDIA_GRANT_READY, event.type());
        assertForbiddenFieldsAbsent(json);
    }

    @Test
    void participantProjectionExcludesGrantSecretsAndUnauthorisedFields() throws Exception {
        UUID accountId = UUID.randomUUID();
        ParticipantMediaGrantReadyProjectionMapper.InternalMediaGrantReady source =
                new ParticipantMediaGrantReadyProjectionMapper.InternalMediaGrantReady(
                        "1.0",
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        3,
                        OffsetDateTime.now(),
                        UUID.randomUUID(),
                        accountId,
                        true,
                        OffsetDateTime.now().plusMinutes(1));
        MediaGrantReadyEvent event = new ParticipantMediaGrantReadyProjectionMapper()
                .map(source, new ParticipantMediaGrantReadyProjectionMapper.Recipient(accountId));
        assertForbiddenFieldsAbsent(mapper.writeValueAsString(event));
        String components = java.util.Arrays.stream(source.getClass().getRecordComponents())
                .map(java.lang.reflect.RecordComponent::getName)
                .collect(java.util.stream.Collectors.joining(","));
        for (String field : List.of("participantToken", "serverUrl", "roomName", "e2eeEnvelope")) {
            assertFalse(components.contains(field), field + " must not enter WebSocket event state");
        }
    }

    private void assertForbiddenFieldsAbsent(String json) {
        for (String field : List.of(
                "participantToken",
                "serverUrl",
                "roomName",
                "e2eeEnvelope",
                "vector",
                "strikeTotal",
                "privateIdentity",
                "reportNotes")) {
            assertFalse(json.contains("\"" + field + "\""), field + " must be absent");
        }
    }

    private Path findFixture() {
        Path directory = Path.of(System.getProperty("user.dir")).toAbsolutePath();
        for (int depth = 0; depth < 6; depth++) {
            Path candidate = directory.resolve("contracts/websocket/examples/media-grant-ready.json");
            if (Files.exists(candidate)) return candidate;
            if (directory.getParent() != null) directory = directory.getParent();
        }
        throw new IllegalStateException("Shared media-grant-ready golden fixture not found");
    }
}
