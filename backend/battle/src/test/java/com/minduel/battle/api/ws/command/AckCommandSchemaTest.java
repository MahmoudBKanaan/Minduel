package com.minduel.battle.api.ws.command;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

final class AckCommandSchemaTest {
    private final WebSocketCommandObjectMapper mapper = new WebSocketCommandObjectMapper();

    @Test
    void acceptsValidCommand() throws Exception {
        assertEquals(4, mapper.readAckTextFrame(validJson()).payload().acknowledgedSequence());
    }

    @Test
    void rejectsMalformedCommand() {
        assertThrows(
                Exception.class,
                () -> mapper.readAckTextFrame(
                        validJson().replace("\"acknowledgedSequence\":4", "\"acknowledgedSequence\":-1")));
    }

    @Test
    void rejectsOversizedCommand() {
        assertThrows(IllegalArgumentException.class, () -> mapper.readAckTextFrame("x".repeat(16 * 1024 + 1)));
    }

    private String validJson() {
        return "{\"schemaVersion\":\"1.0\",\"clientCommandId\":\"0190c9ec-4bd8-7d7f-8a54-13ae7df1cc35\","
                + "\"type\":\"ACK\",\"battleId\":\"0190c9ec-4bd8-7d7f-8a54-13ae7df1cc36\","
                + "\"expectedSequence\":5,\"sentAt\":\"2026-07-19T00:00:00Z\","
                + "\"payload\":{\"acknowledgedSequence\":4}}";
    }
}
