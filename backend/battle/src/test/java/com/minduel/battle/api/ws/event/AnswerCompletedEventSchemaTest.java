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

final class AnswerCompletedEventSchemaTest {
    private final JsonMapper mapper = JsonMapper.builder()
            .findAndAddModules()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .build();

    @Test
    void validatesSharedGoldenPayload() throws Exception {
        String json = Files.readString(findFixture());
        AnswerCompletedEvent event = mapper.readValue(json, AnswerCompletedEvent.class);
        assertEquals(AnswerCompletedEvent.Type.ANSWER_COMPLETED, event.type());
        assertEquals(AnswerCompletedEvent.Seat.A, event.payload().speakerSeat());
        assertForbiddenFieldsAbsent(json);
    }

    @Test
    void participantProjectionExcludesAudioScoreAndRecipientSensitiveFields() throws Exception {
        UUID accountId = UUID.randomUUID();
        ParticipantAnswerCompletedProjectionMapper.InternalAnswerCompleted source =
                new ParticipantAnswerCompletedProjectionMapper.InternalAnswerCompleted(
                        "1.0",
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        8,
                        OffsetDateTime.now(),
                        UUID.randomUUID(),
                        List.of(accountId, UUID.randomUUID()),
                        1,
                        UUID.randomUUID(),
                        AnswerCompletedEvent.Seat.A,
                        "private-audio",
                        "private transcript",
                        9,
                        List.of(0.2),
                        4,
                        Map.of("email", "private@example.invalid"),
                        "private note");
        AnswerCompletedEvent event = new ParticipantAnswerCompletedProjectionMapper()
                .map(source, new ParticipantAnswerCompletedProjectionMapper.Recipient(accountId));
        assertForbiddenFieldsAbsent(mapper.writeValueAsString(event));
    }

    private void assertForbiddenFieldsAbsent(String json) {
        for (String field : List.of(
                "audio",
                "audioReference",
                "transcript",
                "score",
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
            Path candidate = directory.resolve("contracts/websocket/examples/answer-completed.json");
            if (Files.exists(candidate)) return candidate;
            if (directory.getParent() != null) directory = directory.getParent();
        }
        throw new IllegalStateException("Shared answer-completed golden fixture not found");
    }
}
