package com.minduel.battle.api.ws.command;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

final class CompetitionVoteCommandSchemaTest {
    private final WebSocketCommandObjectMapper mapper = new WebSocketCommandObjectMapper();

    @Test
    void valid() throws Exception {
        assertEquals(
                CompetitionVoteCommand.Type.COMPETITION_VOTE,
                mapper.readCompetitionVoteTextFrame(json()).type());
    }

    @Test
    void malformed() {
        assertThrows(
                Exception.class,
                () -> mapper.readCompetitionVoteTextFrame(
                        json().replace("\"optionSetVersion\":2", "\"optionSetVersion\":-1")));
    }

    @Test
    void oversized() {
        assertThrows(
                IllegalArgumentException.class, () -> mapper.readCompetitionVoteTextFrame("x".repeat(16 * 1024 + 1)));
    }

    private String json() {
        return "{\"schemaVersion\":\"1.0\",\"clientCommandId\":\"0190c9ec-4bd8-7d7f-8a54-13ae7df1cc35\",\"type\":\"COMPETITION_VOTE\",\"battleId\":\"0190c9ec-4bd8-7d7f-8a54-13ae7df1cc36\",\"expectedSequence\":2,\"sentAt\":\"2026-07-19T00:00:00Z\",\"payload\":{\"competitionVersionId\":\"0190c9ec-4bd8-7d7f-8a54-13ae7df1cc37\",\"optionSetVersion\":2}}";
    }
}
