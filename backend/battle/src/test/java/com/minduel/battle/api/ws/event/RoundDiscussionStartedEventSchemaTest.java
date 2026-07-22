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

final class RoundDiscussionStartedEventSchemaTest {
    private final JsonMapper mapper = JsonMapper.builder()
            .findAndAddModules()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .build();

    @Test
    void validatesSharedGoldenPayload() throws Exception {
        String json = Files.readString(findFixture());
        RoundDiscussionStartedEvent event = mapper.readValue(json, RoundDiscussionStartedEvent.class);
        assertEquals(RoundDiscussionStartedEvent.Type.ROUND_DISCUSSION_STARTED, event.type());
        assertEquals(1, event.payload().roundNumber());
        assertForbiddenFieldsAbsent(json);
    }

    @Test
    void participantProjectionExcludesRecipientSensitiveFields() throws Exception {
        UUID accountId = UUID.randomUUID();
        ParticipantRoundDiscussionStartedProjectionMapper.InternalRoundDiscussionStarted source = source(accountId);
        RoundDiscussionStartedEvent event = new ParticipantRoundDiscussionStartedProjectionMapper()
                .map(source, new ParticipantRoundDiscussionStartedProjectionMapper.Recipient(accountId));
        assertForbiddenFieldsAbsent(mapper.writeValueAsString(event));
    }

    @Test
    void rejectsProjectionToNonParticipant() {
        assertThrows(SecurityException.class, () -> new ParticipantRoundDiscussionStartedProjectionMapper()
                .map(
                        source(UUID.randomUUID()),
                        new ParticipantRoundDiscussionStartedProjectionMapper.Recipient(UUID.randomUUID())));
    }

    private ParticipantRoundDiscussionStartedProjectionMapper.InternalRoundDiscussionStarted source(UUID accountId) {
        OffsetDateTime startedAt = OffsetDateTime.parse("2026-07-19T00:13:00Z");
        return new ParticipantRoundDiscussionStartedProjectionMapper.InternalRoundDiscussionStarted(
                "1.0",
                UUID.randomUUID(),
                UUID.randomUUID(),
                13,
                startedAt,
                UUID.randomUUID(),
                List.of(accountId, UUID.randomUUID()),
                1,
                startedAt,
                startedAt.plusMinutes(1),
                startedAt.plusMinutes(2),
                List.of(0.2),
                6,
                Map.of("email", "private@example.invalid"),
                "private report note");
    }

    private void assertForbiddenFieldsAbsent(String json) {
        for (String field : List.of("vector", "strikeTotal", "privateIdentity", "reportNotes")) {
            assertFalse(json.contains("\"" + field + "\""), field + " must be absent");
        }
    }

    private Path findFixture() {
        Path directory = Path.of(System.getProperty("user.dir")).toAbsolutePath();
        for (int depth = 0; depth < 6; depth++) {
            Path candidate = directory.resolve("contracts/websocket/examples/round-discussion-started.json");
            if (Files.exists(candidate)) return candidate;
            if (directory.getParent() != null) directory = directory.getParent();
        }
        throw new IllegalStateException("Shared round-discussion-started golden fixture not found");
    }
}
