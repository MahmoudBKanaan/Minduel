package com.minduel.battle.api.ws.command;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

final class WebSocketCommandObjectMapperTest {
    private final WebSocketCommandObjectMapper mapper = new WebSocketCommandObjectMapper();

    @Test
    void mapsStrictMatchAcceptCommand() throws Exception {
        MatchAcceptCommand command = mapper.readMatchAcceptTextFrame(validJson());
        assertEquals(MatchAcceptCommand.Decision.ACCEPT, command.payload().decision());
    }

    @Test
    void rejectsUnknownProperty() {
        assertThrows(
                Exception.class,
                () -> mapper.readMatchAcceptTextFrame(
                        validJson().replace("\"payload\":", "\"unknown\":true,\"payload\":")));
    }

    @Test
    void rejectsBinaryFrame() {
        assertThrows(IllegalArgumentException.class, () -> mapper.readMatchAcceptBinaryFrame(new byte[] {1}));
    }

    @Test
    void rejectsFrameOver16KiB() {
        assertThrows(
                IllegalArgumentException.class,
                () -> mapper.readMatchAcceptTextFrame(
                        "x".repeat(WebSocketCommandObjectMapper.MAX_TEXT_FRAME_BYTES + 1)));
    }

    private String validJson() {
        return "{\"schemaVersion\":\"1.0\",\"clientCommandId\":\"0190c9ec-4bd8-7d7f-8a54-13ae7df1cc35\","
                + "\"type\":\"MATCH_ACCEPT\",\"battleId\":\"0190c9ec-4bd8-7d7f-8a54-13ae7df1cc36\","
                + "\"expectedSequence\":2,\"sentAt\":\"2026-07-19T00:00:00Z\",\"payload\":{"
                + "\"decision\":\"ACCEPT\",\"matchId\":\"0190c9ec-4bd8-7d7f-8a54-13ae7df1cc37\","
                + "\"expectedLeaseVersion\":1}}";
    }
}
