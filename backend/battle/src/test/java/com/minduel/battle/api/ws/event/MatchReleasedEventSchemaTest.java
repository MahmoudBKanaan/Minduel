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

final class MatchReleasedEventSchemaTest {
    private final JsonMapper mapper = JsonMapper.builder()
            .findAndAddModules()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .build();

    @Test
    void validatesSharedGoldenPayload() throws Exception {
        String json = Files.readString(findFixture());
        MatchReleasedEvent event = mapper.readValue(json, MatchReleasedEvent.class);
        assertEquals(MatchReleasedEvent.Type.MATCH_RELEASED, event.type());
        assertEquals(MatchReleasedEvent.Reason.EXPIRED, event.payload().reason());
        assertForbiddenFieldsAbsent(json);
    }

    @Test
    void participantProjectionExcludesUnauthorisedFields() throws Exception {
        UUID accountId = UUID.randomUUID();
        ParticipantMatchReleasedProjectionMapper.InternalMatchReleased source =
                new ParticipantMatchReleasedProjectionMapper.InternalMatchReleased(
                        "1.0",
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        2,
                        OffsetDateTime.now(),
                        UUID.randomUUID(),
                        accountId,
                        UUID.randomUUID(),
                        MatchReleasedEvent.Reason.INVALIDATED,
                        null,
                        List.of(0.2),
                        6,
                        Map.of("email", "private@example.invalid"),
                        "private note");
        MatchReleasedEvent event = new ParticipantMatchReleasedProjectionMapper()
                .map(source, new ParticipantMatchReleasedProjectionMapper.Recipient(accountId));
        assertForbiddenFieldsAbsent(mapper.writeValueAsString(event));
    }

    private void assertForbiddenFieldsAbsent(String json) {
        for (String field : List.of("vector", "strikeTotal", "privateIdentity", "reportNotes")) {
            assertFalse(json.contains("\"" + field + "\""), field + " must be absent");
        }
    }

    private Path findFixture() {
        Path directory = Path.of(System.getProperty("user.dir")).toAbsolutePath();
        for (int depth = 0; depth < 6; depth++) {
            Path candidate = directory.resolve("contracts/websocket/examples/match-released.json");
            if (Files.exists(candidate)) return candidate;
            if (directory.getParent() != null) directory = directory.getParent();
        }
        throw new IllegalStateException("Shared match-released golden fixture not found");
    }
}
