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

final class CompetitionSelectedEventSchemaTest {
    private final JsonMapper mapper = JsonMapper.builder()
            .findAndAddModules()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .build();

    @Test
    void validatesSharedGoldenPayload() throws Exception {
        String json = Files.readString(findFixture());
        CompetitionSelectedEvent event = mapper.readValue(json, CompetitionSelectedEvent.class);
        assertEquals(CompetitionSelectedEvent.Type.COMPETITION_SELECTED, event.type());
        assertEquals(
                CompetitionSelectedEvent.SelectionReason.COMMON, event.payload().selectionReason());
        assertForbiddenFieldsAbsent(json);
    }

    @Test
    void participantProjectionExcludesMatchingAndRecipientSensitiveFields() throws Exception {
        UUID accountId = UUID.randomUUID();
        ParticipantCompetitionSelectedProjectionMapper.InternalCompetitionSelected source =
                new ParticipantCompetitionSelectedProjectionMapper.InternalCompetitionSelected(
                        "1.0",
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        5,
                        OffsetDateTime.now(),
                        UUID.randomUUID(),
                        accountId,
                        UUID.randomUUID(),
                        "Safe title",
                        CompetitionSelectedEvent.SelectionReason.FALLBACK,
                        "private matching rationale",
                        List.of(0.2),
                        3,
                        Map.of("email", "private@example.invalid"),
                        "private note");
        CompetitionSelectedEvent event = new ParticipantCompetitionSelectedProjectionMapper()
                .map(source, new ParticipantCompetitionSelectedProjectionMapper.Recipient(accountId));
        assertForbiddenFieldsAbsent(mapper.writeValueAsString(event));
    }

    private void assertForbiddenFieldsAbsent(String json) {
        for (String field : List.of("matchingRationale", "vector", "strikeTotal", "privateIdentity", "reportNotes")) {
            assertFalse(json.contains("\"" + field + "\""), field + " must be absent");
        }
    }

    private Path findFixture() {
        Path directory = Path.of(System.getProperty("user.dir")).toAbsolutePath();
        for (int depth = 0; depth < 6; depth++) {
            Path candidate = directory.resolve("contracts/websocket/examples/competition-selected.json");
            if (Files.exists(candidate)) return candidate;
            if (directory.getParent() != null) directory = directory.getParent();
        }
        throw new IllegalStateException("Shared competition-selected golden fixture not found");
    }
}
