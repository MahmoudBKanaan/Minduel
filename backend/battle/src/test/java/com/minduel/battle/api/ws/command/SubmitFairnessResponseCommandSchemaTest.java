package com.minduel.battle.api.ws.command;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

final class SubmitFairnessResponseCommandSchemaTest {
    private final WebSocketCommandObjectMapper mapper = new WebSocketCommandObjectMapper();

    @Test
    void acceptsValidCommand() throws Exception {
        SubmitFairnessResponseCommand command = mapper.readSubmitFairnessResponseTextFrame(validJson());
        assertEquals(SubmitFairnessResponseCommand.Type.SUBMIT_FAIRNESS_RESPONSE, command.type());
        assertEquals(
                SubmitFairnessResponseCommand.Response.UNFAIR, command.payload().response());
    }

    @Test
    void rejectsMalformedCommand() {
        String malformed = validJson().replace("\"UNFAIR\"", "\"UNKNOWN\"");
        assertThrows(Exception.class, () -> mapper.readSubmitFairnessResponseTextFrame(malformed));
    }

    @Test
    void rejectsOversizedCommand() {
        assertThrows(
                IllegalArgumentException.class,
                () -> mapper.readSubmitFairnessResponseTextFrame("x".repeat(16 * 1024 + 1)));
    }

    private String validJson() {
        return "{\"schemaVersion\":\"1.0\",\"clientCommandId\":\"0190c9ec-4bd8-7d7f-8a54-13ae7df1cc35\","
                + "\"type\":\"SUBMIT_FAIRNESS_RESPONSE\",\"battleId\":\"0190c9ec-4bd8-7d7f-8a54-13ae7df1cc36\","
                + "\"expectedSequence\":2,\"sentAt\":\"2026-07-19T00:00:00Z\",\"payload\":{"
                + "\"roundNumber\":3,\"receivedScoreId\":\"0190c9ec-4bd8-7d7f-8a54-13ae7df1cc37\","
                + "\"response\":\"UNFAIR\"}}";
    }
}
