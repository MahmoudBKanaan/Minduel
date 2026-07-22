package com.minduel.battle.api.ws.command;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

final class NextRoundReadyCommandSchemaTest {
    private final WebSocketCommandObjectMapper mapper = new WebSocketCommandObjectMapper();

    @Test
    void acceptsValidCommand() throws Exception {
        assertTrue(mapper.readNextRoundReadyTextFrame(validJson()).payload().ready());
    }

    @Test
    void rejectsMalformedCommand() {
        assertThrows(
                Exception.class,
                () -> mapper.readNextRoundReadyTextFrame(
                        validJson().replace("\"roundNumber\":3", "\"roundNumber\":0")));
    }

    @Test
    void rejectsOversizedCommand() {
        assertThrows(
                IllegalArgumentException.class, () -> mapper.readNextRoundReadyTextFrame("x".repeat(16 * 1024 + 1)));
    }

    private String validJson() {
        return "{\"schemaVersion\":\"1.0\",\"clientCommandId\":\"0190c9ec-4bd8-7d7f-8a54-13ae7df1cc35\","
                + "\"type\":\"NEXT_ROUND_READY\",\"battleId\":\"0190c9ec-4bd8-7d7f-8a54-13ae7df1cc36\","
                + "\"expectedSequence\":2,\"sentAt\":\"2026-07-19T00:00:00Z\","
                + "\"payload\":{\"roundNumber\":3,\"ready\":true}}";
    }
}
