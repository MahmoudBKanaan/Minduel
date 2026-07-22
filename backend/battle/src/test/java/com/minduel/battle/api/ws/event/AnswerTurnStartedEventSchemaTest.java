package com.minduel.battle.api.ws.event;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

final class AnswerTurnStartedEventSchemaTest {
    private final JsonMapper mapper = JsonMapper.builder()
            .findAndAddModules()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .build();

    @Test
    void validatesSharedGoldenPayload() throws Exception {
        String json = Files.readString(findFixture());
        AnswerTurnStartedEvent event = mapper.readValue(json, AnswerTurnStartedEvent.class);
        assertEquals(AnswerTurnStartedEvent.Type.ANSWER_TURN_STARTED, event.type());
        assertEquals(AnswerTurnStartedEvent.Seat.A, event.payload().speakerSeat());
        assertForbiddenFieldsAbsent(json);
    }

    @Test
    void participantProjectionExcludesAudioAndRecipientSensitiveFields() throws Exception {
        UUID accountId = UUID.randomUUID();
        ParticipantAnswerTurnStartedProjectionMapper.InternalAnswerTurnStarted source =
                new ParticipantAnswerTurnStartedProjectionMapper.InternalAnswerTurnStarted(
                        "1.0",
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        7,
                        OffsetDateTime.now(),
                        UUID.randomUUID(),
                        List.of(accountId, UUID.randomUUID()),
                        1,
                        UUID.randomUUID(),
                        AnswerTurnStartedEvent.Seat.A,
                        OffsetDateTime.now().plusMinutes(1),
                        OffsetDateTime.now().plusSeconds(50),
                        "private-track",
                        "prohibited-recording",
                        List.of(0.2),
                        4,
                        Map.of("email", "private@example.invalid"),
                        "private note");
        AnswerTurnStartedEvent event = new ParticipantAnswerTurnStartedProjectionMapper()
                .map(source, new ParticipantAnswerTurnStartedProjectionMapper.Recipient(accountId));
        assertForbiddenFieldsAbsent(mapper.writeValueAsString(event));
    }

    private void assertForbiddenFieldsAbsent(String json) {
        for (String field : List.of(
                "audio",
                "audioTrackId",
                "recordingReference",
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
            Path candidate = directory.resolve("contracts/websocket/examples/answer-turn-started.json");
            if (Files.exists(candidate)) return candidate;
            if (directory.getParent() != null) directory = directory.getParent();
        }
        throw new IllegalStateException("Shared answer-turn-started golden fixture not found");
    }
}
