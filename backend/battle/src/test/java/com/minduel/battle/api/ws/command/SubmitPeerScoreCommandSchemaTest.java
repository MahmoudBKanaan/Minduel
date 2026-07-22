package com.minduel.battle.api.ws.command;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

final class SubmitPeerScoreCommandSchemaTest {
    private final WebSocketCommandObjectMapper mapper = new WebSocketCommandObjectMapper();

    @Test
    void acceptsValidCommand() throws Exception {
        SubmitPeerScoreCommand command = mapper.readSubmitPeerScoreTextFrame(validJson());
        assertEquals(SubmitPeerScoreCommand.Type.SUBMIT_PEER_SCORE, command.type());
        assertEquals(8, command.payload().score());
    }

    @Test
    void rejectsMalformedCommand() {
        String malformed = validJson().replace("\"score\":8", "\"score\":11");
        assertThrows(Exception.class, () -> mapper.readSubmitPeerScoreTextFrame(malformed));
    }

    @Test
    void rejectsOversizedCommand() {
        assertThrows(
                IllegalArgumentException.class,
                () -> mapper.readSubmitPeerScoreTextFrame("x".repeat(16 * 1024 + 1)));
    }

    private String validJson() {
        return "{\"schemaVersion\":\"1.0\",\"clientCommandId\":\"0190c9ec-4bd8-7d7f-8a54-13ae7df1cc35\","
                + "\"type\":\"SUBMIT_PEER_SCORE\",\"battleId\":\"0190c9ec-4bd8-7d7f-8a54-13ae7df1cc36\","
                + "\"expectedSequence\":2,\"sentAt\":\"2026-07-19T00:00:00Z\",\"payload\":{"
                + "\"roundNumber\":3,\"answerTurnId\":\"0190c9ec-4bd8-7d7f-8a54-13ae7df1cc37\",\"score\":8}}";
    }
}
