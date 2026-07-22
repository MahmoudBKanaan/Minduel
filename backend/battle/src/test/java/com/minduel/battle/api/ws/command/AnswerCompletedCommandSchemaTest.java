package com.minduel.battle.api.ws.command;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

final class AnswerCompletedCommandSchemaTest {
    private final WebSocketCommandObjectMapper mapper = new WebSocketCommandObjectMapper();

    @Test
    void acceptsValidCommand() throws Exception {
        AnswerCompletedCommand command = mapper.readAnswerCompletedTextFrame(validJson());
        assertEquals(AnswerCompletedCommand.Type.ANSWER_COMPLETED, command.type());
        assertEquals(3, command.payload().roundNumber());
    }

    @Test
    void rejectsMalformedCommand() {
        String malformed = validJson().replace("\"roundNumber\":3", "\"roundNumber\":11");
        assertThrows(Exception.class, () -> mapper.readAnswerCompletedTextFrame(malformed));
    }

    @Test
    void rejectsOversizedCommand() {
        assertThrows(
                IllegalArgumentException.class,
                () -> mapper.readAnswerCompletedTextFrame("x".repeat(16 * 1024 + 1)));
    }

    private String validJson() {
        return "{\"schemaVersion\":\"1.0\",\"clientCommandId\":\"0190c9ec-4bd8-7d7f-8a54-13ae7df1cc35\","
                + "\"type\":\"ANSWER_COMPLETED\",\"battleId\":\"0190c9ec-4bd8-7d7f-8a54-13ae7df1cc36\","
                + "\"expectedSequence\":2,\"sentAt\":\"2026-07-19T00:00:00Z\",\"payload\":{"
                + "\"roundNumber\":3,\"answerTurnId\":\"0190c9ec-4bd8-7d7f-8a54-13ae7df1cc37\"}}";
    }
}
