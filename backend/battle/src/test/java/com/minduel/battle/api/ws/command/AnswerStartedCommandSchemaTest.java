package com.minduel.battle.api.ws.command;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

final class AnswerStartedCommandSchemaTest {
    private final WebSocketCommandObjectMapper mapper = new WebSocketCommandObjectMapper();

    @Test
    void valid() throws Exception {
        assertEquals(
                AnswerStartedCommand.Type.ANSWER_STARTED,
                mapper.readAnswerStartedTextFrame(json()).type());
    }

    @Test
    void malformed() {
        assertThrows(
                Exception.class,
                () -> mapper.readAnswerStartedTextFrame(json().replace("\"roundNumber\":3", "\"roundNumber\":0")));
    }

    @Test
    void oversized() {
        assertThrows(
                IllegalArgumentException.class, () -> mapper.readAnswerStartedTextFrame("x".repeat(16 * 1024 + 1)));
    }

    private String json() {
        return "{\"schemaVersion\":\"1.0\",\"clientCommandId\":\"0190c9ec-4bd8-7d7f-8a54-13ae7df1cc35\",\"type\":\"ANSWER_STARTED\",\"battleId\":\"0190c9ec-4bd8-7d7f-8a54-13ae7df1cc36\",\"expectedSequence\":2,\"sentAt\":\"2026-07-19T00:00:00Z\",\"payload\":{\"roundNumber\":3,\"answerTurnId\":\"0190c9ec-4bd8-7d7f-8a54-13ae7df1cc37\"}}";
    }
}
