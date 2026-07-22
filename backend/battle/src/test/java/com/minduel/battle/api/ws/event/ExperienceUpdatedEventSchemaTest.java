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

final class ExperienceUpdatedEventSchemaTest {
    private final JsonMapper mapper = JsonMapper.builder()
            .findAndAddModules()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .build();

    @Test
    void validatesSharedParticipantSpecificGoldenPayload() throws Exception {
        String json = Files.readString(findFixture());
        ExperienceUpdatedEvent event = mapper.readValue(json, ExperienceUpdatedEvent.class);
        assertEquals(1000, event.payload().newTotal());
        assertEquals(ExperienceUpdatedEvent.Type.EXPERIENCE_UPDATED, event.type());
        assertForbiddenFieldsAbsent(json);
    }

    @Test
    void mapperDropsInternalAndOtherParticipantData() throws Exception {
        UUID accountId = UUID.randomUUID();
        ExperienceUpdatedEvent event = new ParticipantExperienceUpdatedProjectionMapper()
                .map(source(accountId), new ParticipantExperienceUpdatedProjectionMapper.Recipient(accountId));
        assertForbiddenFieldsAbsent(mapper.writeValueAsString(event));
        assertEquals(120, event.payload().gain());
    }

    @Test
    void rejectsProjectionToNonParticipant() {
        assertThrows(SecurityException.class, () -> new ParticipantExperienceUpdatedProjectionMapper()
                .map(
                        source(UUID.randomUUID()),
                        new ParticipantExperienceUpdatedProjectionMapper.Recipient(UUID.randomUUID())));
    }

    private ParticipantExperienceUpdatedProjectionMapper.InternalExperienceUpdate source(UUID accountId) {
        var update = new ParticipantExperienceUpdatedProjectionMapper.ParticipantUpdate(
                880, 120, 1000, "progression.conversation_pathfinder");
        return new ParticipantExperienceUpdatedProjectionMapper.InternalExperienceUpdate(
                "1.0",
                UUID.randomUUID(),
                UUID.randomUUID(),
                17,
                OffsetDateTime.parse("2026-07-19T00:20:01Z"),
                UUID.randomUUID(),
                List.of(accountId, UUID.randomUUID()),
                Map.of(accountId, update),
                "1.0",
                List.of(0.2),
                6,
                Map.of("email", "private@example.invalid"),
                "private report note",
                Map.of(UUID.randomUUID(), 4000L));
    }

    private void assertForbiddenFieldsAbsent(String json) {
        for (String field :
                List.of("vector", "strikeTotal", "privateIdentity", "reportNotes", "otherParticipantTotals"))
            assertFalse(json.contains("\"" + field + "\""), field + " must be absent");
    }

    private Path findFixture() {
        Path directory = Path.of(System.getProperty("user.dir")).toAbsolutePath();
        for (int depth = 0; depth < 6; depth++) {
            Path candidate = directory.resolve("contracts/websocket/examples/experience-updated.json");
            if (Files.exists(candidate)) return candidate;
            if (directory.getParent() != null) directory = directory.getParent();
        }
        throw new IllegalStateException("Shared experience-updated golden fixture not found");
    }
}
