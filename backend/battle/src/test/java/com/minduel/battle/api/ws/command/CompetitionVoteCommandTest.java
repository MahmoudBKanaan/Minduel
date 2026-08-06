package com.minduel.battle.api.ws.command;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

final class CompetitionVoteCommandTest {
    private final WebSocketCommandObjectMapper mapper = new WebSocketCommandObjectMapper();

    @Test
    void mapsStrictCompetitionVote() throws Exception {
        assertEquals(2, mapper.readCompetitionVoteTextFrame(valid()).payload().optionSetVersion());
    }

    @Test
    void rejectsUnknownPayloadField() {
        assertThrows(
                Exception.class,
                () -> mapper.readCompetitionVoteTextFrame(
                        valid().replace("\"optionSetVersion\":2", "\"optionSetVersion\":2,\"extra\":true")));
    }

    @Test
    void rejectsMalformedVersion() {
        assertThrows(
                Exception.class,
                () -> mapper.readCompetitionVoteTextFrame(
                        valid().replace("\"optionSetVersion\":2", "\"optionSetVersion\":-1")));
    }

    private String valid() {
        return "{\"schemaVersion\":\"1.0\",\"clientCommandId\":\"0190c9ec-4bd8-7d7f-8a54-13ae7df1cc35\",\"type\":\"COMPETITION_VOTE\",\"battleId\":\"0190c9ec-4bd8-7d7f-8a54-13ae7df1cc36\",\"expectedSequence\":2,\"sentAt\":\"2026-07-19T00:00:00Z\",\"payload\":{\"competitionVersionId\":\"0190c9ec-4bd8-7d7f-8a54-13ae7df1cc37\",\"optionSetVersion\":2}}";
    }
}
