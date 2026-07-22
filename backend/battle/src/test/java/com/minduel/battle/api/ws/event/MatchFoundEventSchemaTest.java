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

final class MatchFoundEventSchemaTest {
    private final JsonMapper mapper = JsonMapper.builder()
            .findAndAddModules()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .build();

    @Test
    void validatesSharedGoldenPayload() throws Exception {
        String json = Files.readString(findFixture());
        MatchFoundEvent event = mapper.readValue(json, MatchFoundEvent.class);
        assertEquals(MatchFoundEvent.Type.MATCH_FOUND, event.type());
        assertEquals("CuriousFalcon", event.payload().safeOpponent().alias());
        assertForbiddenFieldsAbsent(json);
    }

    @Test
    void participantProjectionDropsUnauthorisedInternalFields() throws Exception {
        UUID accountId = UUID.randomUUID();
        ParticipantMatchFoundProjectionMapper.InternalMatchFound source =
                new ParticipantMatchFoundProjectionMapper.InternalMatchFound(
                        "1.0",
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        1,
                        OffsetDateTime.now(),
                        UUID.randomUUID(),
                        accountId,
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        "SafeAlias",
                        "avatar-01",
                        OffsetDateTime.now().plusSeconds(30),
                        MatchFoundEvent.Mode.RANDOM,
                        null,
                        List.of(0.5),
                        7,
                        Map.of("email", "private@example.invalid"),
                        "private report note");
        MatchFoundEvent event = new ParticipantMatchFoundProjectionMapper()
                .map(source, new ParticipantMatchFoundProjectionMapper.Recipient(accountId));
        assertForbiddenFieldsAbsent(mapper.writeValueAsString(event));
    }

    @Test
    void rejectsProjectionToAnotherParticipant() {
        ParticipantMatchFoundProjectionMapper.InternalMatchFound source =
                new ParticipantMatchFoundProjectionMapper.InternalMatchFound(
                        "1.0",
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        1,
                        OffsetDateTime.now(),
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        "SafeAlias",
                        "avatar-01",
                        OffsetDateTime.now().plusSeconds(30),
                        MatchFoundEvent.Mode.RANDOM,
                        null,
                        List.of(),
                        0,
                        Map.of(),
                        null);
        assertThrows(SecurityException.class, () -> new ParticipantMatchFoundProjectionMapper()
                .map(source, new ParticipantMatchFoundProjectionMapper.Recipient(UUID.randomUUID())));
    }

    private void assertForbiddenFieldsAbsent(String json) {
        for (String field : List.of("vector", "strikeTotal", "privateIdentity", "reportNotes")) {
            assertFalse(json.contains("\"" + field + "\""), field + " must be absent");
        }
    }

    private Path findFixture() {
        Path directory = Path.of(System.getProperty("user.dir")).toAbsolutePath();
        for (int depth = 0; depth < 6; depth++) {
            Path candidate = directory.resolve("contracts/websocket/examples/match-found.json");
            if (Files.exists(candidate)) return candidate;
            if (directory.getParent() != null) directory = directory.getParent();
        }
        throw new IllegalStateException("Shared match-found golden fixture not found");
    }
}
