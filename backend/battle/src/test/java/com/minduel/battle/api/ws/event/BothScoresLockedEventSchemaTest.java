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

final class BothScoresLockedEventSchemaTest {
    private final JsonMapper mapper = JsonMapper.builder()
            .findAndAddModules()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .build();

    @Test
    void validatesSharedGoldenPayload() throws Exception {
        String json = Files.readString(findFixture());
        BothScoresLockedEvent event = mapper.readValue(json, BothScoresLockedEvent.class);
        assertEquals(BothScoresLockedEvent.Type.BOTH_SCORES_LOCKED, event.type());
        assertEquals(1, event.payload().roundNumber());
        assertForbiddenFieldsAbsent(json);
    }

    @Test
    void participantProjectionExcludesScoresAndRecipientSensitiveFields() throws Exception {
        UUID accountId = UUID.randomUUID();
        ParticipantBothScoresLockedProjectionMapper.InternalBothScoresLocked source =
                new ParticipantBothScoresLockedProjectionMapper.InternalBothScoresLocked(
                        "1.0",
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        10,
                        OffsetDateTime.now(),
                        UUID.randomUUID(),
                        List.of(accountId, UUID.randomUUID()),
                        1,
                        OffsetDateTime.now(),
                        8,
                        7,
                        List.of(0.2),
                        5,
                        Map.of("email", "private@example.invalid"),
                        "private note");
        BothScoresLockedEvent event = new ParticipantBothScoresLockedProjectionMapper()
                .map(source, new ParticipantBothScoresLockedProjectionMapper.Recipient(accountId));
        assertForbiddenFieldsAbsent(mapper.writeValueAsString(event));
    }

    private void assertForbiddenFieldsAbsent(String json) {
        for (String field : List.of(
                "score", "seatAScore", "seatBScore", "vector", "strikeTotal", "privateIdentity", "reportNotes")) {
            assertFalse(json.contains("\"" + field + "\""), field + " must be absent");
        }
    }

    private Path findFixture() {
        Path directory = Path.of(System.getProperty("user.dir")).toAbsolutePath();
        for (int depth = 0; depth < 6; depth++) {
            Path candidate = directory.resolve("contracts/websocket/examples/both-scores-locked.json");
            if (Files.exists(candidate)) return candidate;
            if (directory.getParent() != null) directory = directory.getParent();
        }
        throw new IllegalStateException("Shared both-scores-locked golden fixture not found");
    }
}
