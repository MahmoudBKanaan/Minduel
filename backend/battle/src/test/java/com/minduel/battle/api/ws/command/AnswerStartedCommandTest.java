package com.minduel.battle.api.ws.command;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

final class AnswerStartedCommandTest {
    private final WebSocketCommandObjectMapper mapper = new WebSocketCommandObjectMapper();

    @Test
    void mapsStrictAnswerStarted() throws Exception {
        assertEquals(3, mapper.readAnswerStartedTextFrame(valid()).payload().roundNumber());
    }

    @Test
    void rejectsRoundOutsideRange() {
        assertThrows(
                Exception.class,
                () -> mapper.readAnswerStartedTextFrame(valid().replace("\"roundNumber\":3", "\"roundNumber\":11")));
    }

    @Test
    void rejectsUnknownPayloadField() {
        assertThrows(
                Exception.class,
                () -> mapper.readAnswerStartedTextFrame(
                        valid().replace("\"roundNumber\":3", "\"roundNumber\":3,\"extra\":true")));
    }

    private String valid() {
        return "{\"schemaVersion\":\"1.0\",\"clientCommandId\":\"0190c9ec-4bd8-7d7f-8a54-13ae7df1cc35\",\"type\":\"ANSWER_STARTED\",\"battleId\":\"0190c9ec-4bd8-7d7f-8a54-13ae7df1cc36\",\"expectedSequence\":2,\"sentAt\":\"2026-07-19T00:00:00Z\",\"payload\":{\"roundNumber\":3,\"answerTurnId\":\"0190c9ec-4bd8-7d7f-8a54-13ae7df1cc37\"}}";
    }
}
