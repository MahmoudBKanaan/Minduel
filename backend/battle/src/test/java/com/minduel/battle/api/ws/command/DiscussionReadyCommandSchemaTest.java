package com.minduel.battle.api.ws.command;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

final class DiscussionReadyCommandSchemaTest {
    private final WebSocketCommandObjectMapper mapper = new WebSocketCommandObjectMapper();

    @Test
    void acceptsValidCommand() throws Exception {
        DiscussionReadyCommand command = mapper.readDiscussionReadyTextFrame(validJson());
        assertTrue(command.payload().ready());
        assertFalse(command.payload().requestExtension());
    }

    @Test
    void rejectsMalformedCommand() {
        String malformed = validJson().replace("\"ready\":true", "\"ready\":\"yes\"");
        assertThrows(Exception.class, () -> mapper.readDiscussionReadyTextFrame(malformed));
    }

    @Test
    void rejectsOversizedCommand() {
        assertThrows(
                IllegalArgumentException.class, () -> mapper.readDiscussionReadyTextFrame("x".repeat(16 * 1024 + 1)));
    }

    private String validJson() {
        return "{\"schemaVersion\":\"1.0\",\"clientCommandId\":\"0190c9ec-4bd8-7d7f-8a54-13ae7df1cc35\","
                + "\"type\":\"DISCUSSION_READY\",\"battleId\":\"0190c9ec-4bd8-7d7f-8a54-13ae7df1cc36\","
                + "\"expectedSequence\":2,\"sentAt\":\"2026-07-19T00:00:00Z\","
                + "\"payload\":{\"roundNumber\":3,\"ready\":true,\"requestExtension\":false}}";
    }
}
