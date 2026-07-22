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

final class CompetitionOptionsEventSchemaTest {
    private final JsonMapper mapper = JsonMapper.builder()
            .findAndAddModules()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .build();

    @Test
    void validatesSharedGoldenPayload() throws Exception {
        String json = Files.readString(findFixture());
        CompetitionOptionsEvent event = mapper.readValue(json, CompetitionOptionsEvent.class);
        assertEquals(CompetitionOptionsEvent.Type.COMPETITION_OPTIONS, event.type());
        assertEquals(2, event.payload().options().size());
        assertForbiddenFieldsAbsent(json);
    }

    @Test
    void participantProjectionExcludesMatchingAndRecipientSensitiveFields() throws Exception {
        UUID accountId = UUID.randomUUID();
        ParticipantCompetitionOptionsProjectionMapper.InternalOption option =
                new ParticipantCompetitionOptionsProjectionMapper.InternalOption(
                        UUID.randomUUID(),
                        "Safe title",
                        List.of("CONTENT_WARNING"),
                        CompetitionOptionsEvent.Difficulty.BEGINNER,
                        CompetitionOptionsEvent.ActivityBucket.ACTIVE,
                        0.98,
                        List.of(0.2, -0.1));
        ParticipantCompetitionOptionsProjectionMapper.InternalCompetitionOptions source =
                new ParticipantCompetitionOptionsProjectionMapper.InternalCompetitionOptions(
                        "1.0",
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        4,
                        OffsetDateTime.now(),
                        UUID.randomUUID(),
                        accountId,
                        1,
                        List.of(option),
                        4,
                        Map.of("email", "private@example.invalid"),
                        "private note");
        CompetitionOptionsEvent event = new ParticipantCompetitionOptionsProjectionMapper()
                .map(source, new ParticipantCompetitionOptionsProjectionMapper.Recipient(accountId));
        assertForbiddenFieldsAbsent(mapper.writeValueAsString(event));
    }

    private void assertForbiddenFieldsAbsent(String json) {
        for (String field : List.of("alignmentScore", "vector", "strikeTotal", "privateIdentity", "reportNotes")) {
            assertFalse(json.contains("\"" + field + "\""), field + " must be absent");
        }
    }

    private Path findFixture() {
        Path directory = Path.of(System.getProperty("user.dir")).toAbsolutePath();
        for (int depth = 0; depth < 6; depth++) {
            Path candidate = directory.resolve("contracts/websocket/examples/competition-options.json");
            if (Files.exists(candidate)) return candidate;
            if (directory.getParent() != null) directory = directory.getParent();
        }
        throw new IllegalStateException("Shared competition-options golden fixture not found");
    }
}
