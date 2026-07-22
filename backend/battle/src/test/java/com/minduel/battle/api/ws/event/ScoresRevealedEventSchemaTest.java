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

final class ScoresRevealedEventSchemaTest {
    private final JsonMapper mapper = JsonMapper.builder()
            .findAndAddModules()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .build();

    @Test
    void validatesSharedParticipantGoldenPayload() throws Exception {
        String json = Files.readString(findFixture());
        ScoresRevealedEvent event = mapper.readValue(json, ScoresRevealedEvent.class);
        assertEquals(ScoresRevealedEvent.Type.SCORES_REVEALED, event.type());
        assertEquals(7, event.payload().receivedScore());
        assertForbiddenFieldsAbsent(json);
    }

    @Test
    void projectionReturnsOnlyEachRecipientsReceivedScore() throws Exception {
        UUID accountA = UUID.randomUUID();
        UUID accountB = UUID.randomUUID();
        ParticipantScoresRevealedProjectionMapper.InternalScoresRevealed source =
                new ParticipantScoresRevealedProjectionMapper.InternalScoresRevealed(
                        "1.0",
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        11,
                        OffsetDateTime.now(),
                        UUID.randomUUID(),
                        1,
                        Map.of(
                                accountA,
                                        new ParticipantScoresRevealedProjectionMapper.ReceivedScore(
                                                UUID.randomUUID(), 7, accountB),
                                accountB,
                                        new ParticipantScoresRevealedProjectionMapper.ReceivedScore(
                                                UUID.randomUUID(), 8, accountA)),
                        List.of(0.2),
                        6,
                        Map.of("email", "private@example.invalid"),
                        "private note");
        ParticipantScoresRevealedProjectionMapper projection = new ParticipantScoresRevealedProjectionMapper();
        ScoresRevealedEvent viewA =
                projection.map(source, new ParticipantScoresRevealedProjectionMapper.Recipient(accountA));
        ScoresRevealedEvent viewB =
                projection.map(source, new ParticipantScoresRevealedProjectionMapper.Recipient(accountB));
        assertEquals(7, viewA.payload().receivedScore());
        assertEquals(8, viewB.payload().receivedScore());
        assertForbiddenFieldsAbsent(mapper.writeValueAsString(viewA));
        assertForbiddenFieldsAbsent(mapper.writeValueAsString(viewB));
    }

    private void assertForbiddenFieldsAbsent(String json) {
        for (String field : List.of(
                "opponentScore",
                "scorerAccountId",
                "strike",
                "strikeTotal",
                "vector",
                "privateIdentity",
                "reportNotes")) {
            assertFalse(json.contains("\"" + field + "\""), field + " must be absent");
        }
    }

    private Path findFixture() {
        Path directory = Path.of(System.getProperty("user.dir")).toAbsolutePath();
        for (int depth = 0; depth < 6; depth++) {
            Path candidate = directory.resolve("contracts/websocket/examples/scores-revealed.json");
            if (Files.exists(candidate)) return candidate;
            if (directory.getParent() != null) directory = directory.getParent();
        }
        throw new IllegalStateException("Shared scores-revealed golden fixture not found");
    }
}
