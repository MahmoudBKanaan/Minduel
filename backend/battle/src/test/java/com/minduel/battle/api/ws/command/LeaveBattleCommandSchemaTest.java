package com.minduel.battle.api.ws.command;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

final class LeaveBattleCommandSchemaTest {
    private final WebSocketCommandObjectMapper mapper = new WebSocketCommandObjectMapper();

    @Test
    void acceptsValidCommand() throws Exception {
        assertEquals(
                LeaveBattleCommand.Reason.SAFETY,
                mapper.readLeaveBattleTextFrame(validJson()).payload().reason());
    }

    @Test
    void rejectsMalformedCommand() {
        assertThrows(
                Exception.class,
                () -> mapper.readLeaveBattleTextFrame(validJson().replace("\"SAFETY\"", "\"OTHER\"")));
    }

    @Test
    void rejectsOversizedCommand() {
        assertThrows(IllegalArgumentException.class, () -> mapper.readLeaveBattleTextFrame("x".repeat(16 * 1024 + 1)));
    }

    private String validJson() {
        return "{\"schemaVersion\":\"1.0\",\"clientCommandId\":\"0190c9ec-4bd8-7d7f-8a54-13ae7df1cc35\","
                + "\"type\":\"LEAVE_BATTLE\",\"battleId\":\"0190c9ec-4bd8-7d7f-8a54-13ae7df1cc36\","
                + "\"expectedSequence\":2,\"sentAt\":\"2026-07-19T00:00:00Z\","
                + "\"payload\":{\"reason\":\"SAFETY\",\"reportIntent\":true}}";
    }
}
