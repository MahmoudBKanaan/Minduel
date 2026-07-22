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

final class BattleResultReadyEventSchemaTest {
    private final JsonMapper mapper = JsonMapper.builder()
            .findAndAddModules()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .build();

    @Test
    void validatesSharedFinalResultGoldenPayload() throws Exception {
        String json = Files.readString(findFixture());
        BattleResultReadyEvent event = mapper.readValue(json, BattleResultReadyEvent.class);
        assertEquals(BattleResultReadyEvent.Type.BATTLE_RESULT_READY, event.type());
        assertEquals(2, event.payload().strikeTotals().opponent());
        assertForbiddenInternalFieldsAbsent(json);
    }

    @Test
    void participantProjectionIncludesFinalTotalsButDropsInternalData() throws Exception {
        UUID accountId = UUID.randomUUID();
        BattleResultReadyEvent event = new ParticipantBattleResultReadyProjectionMapper()
                .map(source(accountId), new ParticipantBattleResultReadyProjectionMapper.Recipient(accountId));
        String json = mapper.writeValueAsString(event);
        assertFalse(json.contains("\"strikeTotal\""));
        assertEquals(1, event.payload().strikeTotals().participant());
        assertForbiddenInternalFieldsAbsent(json);
    }

    @Test
    void rejectsProjectionToNonParticipant() {
        assertThrows(SecurityException.class, () -> new ParticipantBattleResultReadyProjectionMapper()
                .map(
                        source(UUID.randomUUID()),
                        new ParticipantBattleResultReadyProjectionMapper.Recipient(UUID.randomUUID())));
    }

    private ParticipantBattleResultReadyProjectionMapper.InternalResult source(UUID accountId) {
        var result = new ParticipantBattleResultReadyProjectionMapper.ParticipantResult(
                BattleResultReadyEvent.Outcome.WIN,
                new BattleResultReadyEvent.Aliases("BlueFalcon", "QuietRiver"),
                new BattleResultReadyEvent.Scores(74, 69),
                new BattleResultReadyEvent.StrikeTotals(1, 2),
                new BattleResultReadyEvent.Penalties(0, 5),
                new BattleResultReadyEvent.Scores(74, 64),
                120,
                "Conversation Pathfinder");
        return new ParticipantBattleResultReadyProjectionMapper.InternalResult(
                "1.0",
                UUID.randomUUID(),
                UUID.randomUUID(),
                16,
                OffsetDateTime.parse("2026-07-19T00:20:00Z"),
                UUID.randomUUID(),
                List.of(accountId, UUID.randomUUID()),
                Map.of(accountId, result),
                List.of(0.2),
                6,
                Map.of("email", "private@example.invalid"),
                "private report note",
                Map.of("case", "private"));
    }

    private void assertForbiddenInternalFieldsAbsent(String json) {
        for (String field : List.of("vector", "strikeTotal", "privateIdentity", "reportNotes", "moderationData"))
            assertFalse(json.contains("\"" + field + "\""), field + " must be absent");
    }

    private Path findFixture() {
        Path directory = Path.of(System.getProperty("user.dir")).toAbsolutePath();
        for (int depth = 0; depth < 6; depth++) {
            Path candidate = directory.resolve("contracts/websocket/examples/battle-result-ready.json");
            if (Files.exists(candidate)) return candidate;
            if (directory.getParent() != null) directory = directory.getParent();
        }
        throw new IllegalStateException("Shared battle-result-ready golden fixture not found");
    }
}
