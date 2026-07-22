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

final class StateSnapshotEventSchemaTest {
    private final JsonMapper mapper = JsonMapper.builder()
            .findAndAddModules()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .build();

    @Test
    void validatesSharedParticipantSpecificGoldenPayload() throws Exception {
        String json = Files.readString(findFixture());
        StateSnapshotEvent event = mapper.readValue(json, StateSnapshotEvent.class);
        assertEquals(StateSnapshotEvent.Type.STATE_SNAPSHOT, event.type());
        assertEquals(event.sequence(), event.payload().currentSequence());
        assertForbiddenFieldsAbsent(json);
    }

    @Test
    void mapperDropsInternalSensitiveAndOpponentOnlyData() throws Exception {
        UUID accountId = UUID.randomUUID();
        ParticipantStateSnapshotProjectionMapper mapperUnderTest = new ParticipantStateSnapshotProjectionMapper();
        StateSnapshotEvent event = mapperUnderTest.map(
                source(accountId), new ParticipantStateSnapshotProjectionMapper.Recipient(accountId));
        assertForbiddenFieldsAbsent(mapper.writeValueAsString(event));
    }

    @Test
    void rejectsProjectionToNonParticipant() {
        assertThrows(SecurityException.class, () -> new ParticipantStateSnapshotProjectionMapper()
                .map(
                        source(UUID.randomUUID()),
                        new ParticipantStateSnapshotProjectionMapper.Recipient(UUID.randomUUID())));
    }

    private ParticipantStateSnapshotProjectionMapper.InternalSnapshot source(UUID accountId) {
        UUID battleId = UUID.randomUUID();
        var view = new ParticipantStateSnapshotProjectionMapper.ParticipantView(
                new StateSnapshotEvent.Participant(accountId, true, true, true),
                new StateSnapshotEvent.Opponent(UUID.randomUUID(), "BlueFalcon", "avatar-07", true, true),
                new StateSnapshotEvent.ParticipantScores(StateSnapshotEvent.RevealState.OWN_SUBMITTED, 8, null, null));
        return new ParticipantStateSnapshotProjectionMapper.InternalSnapshot(
                "1.0",
                UUID.randomUUID(),
                battleId,
                15,
                OffsetDateTime.parse("2026-07-19T00:16:00Z"),
                UUID.randomUUID(),
                List.of(accountId, UUID.randomUUID()),
                StateSnapshotEvent.State.ACTIVE,
                new StateSnapshotEvent.Round(2, StateSnapshotEvent.Phase.SCORING),
                new StateSnapshotEvent.Deadlines(OffsetDateTime.parse("2026-07-19T00:17:00Z"), null, null, null),
                Map.of(accountId, view),
                List.of(0.2),
                6,
                Map.of("email", "private@example.invalid"),
                "private report note",
                7);
    }

    private void assertForbiddenFieldsAbsent(String json) {
        for (String field :
                List.of("vector", "strikeTotal", "privateIdentity", "reportNotes", "opponentSubmittedScore"))
            assertFalse(json.contains("\"" + field + "\""), field + " must be absent");
    }

    private Path findFixture() {
        Path directory = Path.of(System.getProperty("user.dir")).toAbsolutePath();
        for (int depth = 0; depth < 6; depth++) {
            Path candidate = directory.resolve("contracts/websocket/examples/state-snapshot.json");
            if (Files.exists(candidate)) return candidate;
            if (directory.getParent() != null) directory = directory.getParent();
        }
        throw new IllegalStateException("Shared state-snapshot golden fixture not found");
    }
}
