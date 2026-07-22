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

final class RoundStartedEventSchemaTest {
    private final JsonMapper mapper = JsonMapper.builder()
            .findAndAddModules()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .build();

    @Test
    void validatesSharedGoldenPayload() throws Exception {
        String json = Files.readString(findFixture());
        RoundStartedEvent event = mapper.readValue(json, RoundStartedEvent.class);
        assertEquals(RoundStartedEvent.Type.ROUND_STARTED, event.type());
        assertEquals(RoundStartedEvent.Seat.A, event.payload().firstSpeakerSeat());
        assertForbiddenFieldsAbsent(json);
    }

    @Test
    void participantProjectionExcludesHiddenScoringAndRecipientFields() throws Exception {
        UUID accountId = UUID.randomUUID();
        ParticipantRoundStartedProjectionMapper.InternalRoundStarted source =
                new ParticipantRoundStartedProjectionMapper.InternalRoundStarted(
                        "1.0",
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        6,
                        OffsetDateTime.now(),
                        UUID.randomUUID(),
                        List.of(accountId, UUID.randomUUID()),
                        1,
                        UUID.randomUUID(),
                        "Question wording",
                        "Participant-facing scoring guidance",
                        RoundStartedEvent.Seat.A,
                        OffsetDateTime.now().plusMinutes(1),
                        "hidden rubric",
                        "generated answer key",
                        List.of(0.3),
                        5,
                        Map.of("email", "private@example.invalid"),
                        "private note");
        RoundStartedEvent event = new ParticipantRoundStartedProjectionMapper()
                .map(source, new ParticipantRoundStartedProjectionMapper.Recipient(accountId));
        assertForbiddenFieldsAbsent(mapper.writeValueAsString(event));
    }

    private void assertForbiddenFieldsAbsent(String json) {
        for (String field :
                List.of("hiddenRubric", "answerKey", "vector", "strikeTotal", "privateIdentity", "reportNotes")) {
            assertFalse(json.contains("\"" + field + "\""), field + " must be absent");
        }
    }

    private Path findFixture() {
        Path directory = Path.of(System.getProperty("user.dir")).toAbsolutePath();
        for (int depth = 0; depth < 6; depth++) {
            Path candidate = directory.resolve("contracts/websocket/examples/round-started.json");
            if (Files.exists(candidate)) return candidate;
            if (directory.getParent() != null) directory = directory.getParent();
        }
        throw new IllegalStateException("Shared round-started golden fixture not found");
    }
}
