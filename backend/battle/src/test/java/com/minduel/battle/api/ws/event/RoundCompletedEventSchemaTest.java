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

final class RoundCompletedEventSchemaTest {
    private final JsonMapper mapper = JsonMapper.builder()
            .findAndAddModules()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .build();

    @Test
    void validatesSharedGoldenPayload() throws Exception {
        String json = Files.readString(findFixture());
        RoundCompletedEvent event = mapper.readValue(json, RoundCompletedEvent.class);
        assertEquals(RoundCompletedEvent.Type.ROUND_COMPLETED, event.type());
        assertEquals(2, event.payload().nextRoundNumber());
        assertForbiddenFieldsAbsent(json);
    }

    @Test
    void participantProjectionExcludesScoresAndRecipientSensitiveFields() throws Exception {
        UUID accountId = UUID.randomUUID();
        ParticipantRoundCompletedProjectionMapper.InternalRoundCompleted source = source(accountId);
        RoundCompletedEvent event = new ParticipantRoundCompletedProjectionMapper()
                .map(source, new ParticipantRoundCompletedProjectionMapper.Recipient(accountId));
        assertForbiddenFieldsAbsent(mapper.writeValueAsString(event));
    }

    @Test
    void rejectsProjectionToNonParticipant() {
        assertThrows(SecurityException.class, () -> new ParticipantRoundCompletedProjectionMapper()
                .map(
                        source(UUID.randomUUID()),
                        new ParticipantRoundCompletedProjectionMapper.Recipient(UUID.randomUUID())));
    }

    private ParticipantRoundCompletedProjectionMapper.InternalRoundCompleted source(UUID accountId) {
        OffsetDateTime completedAt = OffsetDateTime.parse("2026-07-19T00:15:00Z");
        return new ParticipantRoundCompletedProjectionMapper.InternalRoundCompleted(
                "1.0",
                UUID.randomUUID(),
                UUID.randomUUID(),
                14,
                completedAt,
                UUID.randomUUID(),
                List.of(accountId, UUID.randomUUID()),
                1,
                completedAt,
                2,
                8,
                7,
                List.of(0.2),
                6,
                Map.of("email", "private@example.invalid"),
                "private report note");
    }

    private void assertForbiddenFieldsAbsent(String json) {
        for (String field :
                List.of("seatAScore", "seatBScore", "vector", "strikeTotal", "privateIdentity", "reportNotes")) {
            assertFalse(json.contains("\"" + field + "\""), field + " must be absent");
        }
    }

    private Path findFixture() {
        Path directory = Path.of(System.getProperty("user.dir")).toAbsolutePath();
        for (int depth = 0; depth < 6; depth++) {
            Path candidate = directory.resolve("contracts/websocket/examples/round-completed.json");
            if (Files.exists(candidate)) return candidate;
            if (directory.getParent() != null) directory = directory.getParent();
        }
        throw new IllegalStateException("Shared round-completed golden fixture not found");
    }
}
