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

final class BattleTerminatedEventSchemaTest {
    private final JsonMapper mapper = JsonMapper.builder()
            .findAndAddModules()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .build();

    @Test
    void validatesSharedSafeTerminationGoldenPayload() throws Exception {
        String json = Files.readString(findFixture());
        BattleTerminatedEvent event = mapper.readValue(json, BattleTerminatedEvent.class);
        assertEquals(BattleTerminatedEvent.Reason.SAFETY, event.payload().reason());
        assertFalse(event.payload().experienceAwarded());
        assertForbiddenFieldsAbsent(json);
    }

    @Test
    void participantProjectionDropsInternalSafetyAndIdentityData() throws Exception {
        UUID accountId = UUID.randomUUID();
        BattleTerminatedEvent event = new ParticipantBattleTerminatedProjectionMapper()
                .map(source(accountId), new ParticipantBattleTerminatedProjectionMapper.Recipient(accountId));
        assertForbiddenFieldsAbsent(mapper.writeValueAsString(event));
        assertFalse(event.payload().experienceAwarded());
    }

    @Test
    void rejectsProjectionToNonParticipant() {
        assertThrows(SecurityException.class, () -> new ParticipantBattleTerminatedProjectionMapper()
                .map(
                        source(UUID.randomUUID()),
                        new ParticipantBattleTerminatedProjectionMapper.Recipient(UUID.randomUUID())));
    }

    @Test
    void rejectsExperienceForAbnormalTermination() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new BattleTerminatedEvent.Payload(
                        BattleTerminatedEvent.Reason.SAFETY,
                        OffsetDateTime.now(),
                        BattleTerminatedEvent.ResultStatus.NOT_AVAILABLE,
                        true,
                        true));
    }

    private ParticipantBattleTerminatedProjectionMapper.InternalTermination source(UUID accountId) {
        var view = new ParticipantBattleTerminatedProjectionMapper.ParticipantTermination(
                BattleTerminatedEvent.ResultStatus.NOT_AVAILABLE, true, false);
        return new ParticipantBattleTerminatedProjectionMapper.InternalTermination(
                "1.0",
                UUID.randomUUID(),
                UUID.randomUUID(),
                18,
                OffsetDateTime.parse("2026-07-19T00:21:00Z"),
                UUID.randomUUID(),
                List.of(accountId, UUID.randomUUID()),
                BattleTerminatedEvent.Reason.SAFETY,
                OffsetDateTime.parse("2026-07-19T00:21:00Z"),
                Map.of(accountId, view),
                List.of(0.2),
                6,
                Map.of("email", "private@example.invalid"),
                "private report note",
                "sensitive moderation reason",
                UUID.randomUUID());
    }

    private void assertForbiddenFieldsAbsent(String json) {
        for (String field : List.of(
                "vector", "strikeTotal", "privateIdentity", "reportNotes", "moderationReason", "reporterAccountId")) {
            assertFalse(json.contains("\"" + field + "\""), field + " must be absent");
        }
    }

    private Path findFixture() {
        Path directory = Path.of(System.getProperty("user.dir")).toAbsolutePath();
        for (int depth = 0; depth < 6; depth++) {
            Path candidate = directory.resolve("contracts/websocket/examples/battle-terminated.json");
            if (Files.exists(candidate)) return candidate;
            if (directory.getParent() != null) directory = directory.getParent();
        }
        throw new IllegalStateException("Shared battle-terminated golden fixture not found");
    }
}
