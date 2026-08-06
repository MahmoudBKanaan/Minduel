package com.minduel.battle.api.ws.command;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

final class MatchAcceptCommandSchemaTest {
    private final WebSocketCommandObjectMapper mapper = new WebSocketCommandObjectMapper();

    @Test
    void acceptsValidCommand() throws Exception {
        assertEquals(
                MatchAcceptCommand.Type.MATCH_ACCEPT,
                mapper.readMatchAcceptTextFrame(valid()).type());
    }

    @Test
    void rejectsMalformedCommand() {
        assertThrows(Exception.class, () -> mapper.readMatchAcceptTextFrame(valid().replace("ACCEPT", "INVALID")));
    }

    @Test
    void rejectsOversizedCommand() {
        assertThrows(IllegalArgumentException.class, () -> mapper.readMatchAcceptTextFrame("x".repeat(16 * 1024 + 1)));
    }

    private String valid() {
        return "{\"schemaVersion\":\"1.0\",\"clientCommandId\":\"0190c9ec-4bd8-7d7f-8a54-13ae7df1cc35\","
                + "\"type\":\"MATCH_ACCEPT\",\"battleId\":\"0190c9ec-4bd8-7d7f-8a54-13ae7df1cc36\","
                + "\"expectedSequence\":2,\"sentAt\":\"2026-07-19T00:00:00Z\",\"payload\":{"
                + "\"decision\":\"ACCEPT\",\"matchId\":\"0190c9ec-4bd8-7d7f-8a54-13ae7df1cc37\","
                + "\"expectedLeaseVersion\":1}}";
    }
}
