package com.minduel.battle.api.ws.event;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

final class PeerScoreAcceptedEventSchemaTest {
    private final JsonMapper mapper = JsonMapper.builder()
            .findAndAddModules()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .build();

    @Test
    void validatesSharedScorerGoldenPayload() throws Exception {
        String json = Files.readString(findFixture());
        PeerScoreAcceptedEvent event = mapper.readValue(json, PeerScoreAcceptedEvent.class);
        assertEquals(PeerScoreAcceptedEvent.Type.PEER_SCORE_ACCEPTED, event.type());
        assertEquals(8, event.payload().ownSubmittedScore());
        assertForbiddenFieldsAbsent(json);
    }

    @Test
    void projectionEchoesScoreOnlyToScorer() throws Exception {
        UUID scorer = UUID.randomUUID();
        UUID opponent = UUID.randomUUID();
        ParticipantPeerScoreAcceptedProjectionMapper.InternalPeerScoreAccepted source =
                new ParticipantPeerScoreAcceptedProjectionMapper.InternalPeerScoreAccepted(
                        "1.0",
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        9,
                        OffsetDateTime.now(),
                        UUID.randomUUID(),
                        List.of(scorer, opponent),
                        scorer,
                        1,
                        UUID.randomUUID(),
                        OffsetDateTime.now(),
                        8,
                        UUID.randomUUID(),
                        List.of(0.1),
                        3,
                        Map.of("email", "private@example.invalid"),
                        "private note");
        ParticipantPeerScoreAcceptedProjectionMapper projection = new ParticipantPeerScoreAcceptedProjectionMapper();
        String scorerJson = mapper.writeValueAsString(
                projection.map(source, new ParticipantPeerScoreAcceptedProjectionMapper.Recipient(scorer)));
        String opponentJson = mapper.writeValueAsString(
                projection.map(source, new ParticipantPeerScoreAcceptedProjectionMapper.Recipient(opponent)));
        assertTrue(scorerJson.contains("\"ownSubmittedScore\":8"));
        assertFalse(opponentJson.contains("\"ownSubmittedScore\""));
        assertForbiddenFieldsAbsent(scorerJson);
        assertForbiddenFieldsAbsent(opponentJson);
    }

    private void assertForbiddenFieldsAbsent(String json) {
        for (String field : List.of(
                "opponentScore", "scoredParticipantId", "vector", "strikeTotal", "privateIdentity", "reportNotes")) {
            assertFalse(json.contains("\"" + field + "\""), field + " must be absent");
        }
    }

    private Path findFixture() {
        Path directory = Path.of(System.getProperty("user.dir")).toAbsolutePath();
        for (int depth = 0; depth < 6; depth++) {
            Path candidate = directory.resolve("contracts/websocket/examples/peer-score-accepted.json");
            if (Files.exists(candidate)) return candidate;
            if (directory.getParent() != null) directory = directory.getParent();
        }
        throw new IllegalStateException("Shared peer-score-accepted golden fixture not found");
    }
}
