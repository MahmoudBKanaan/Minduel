package com.minduel.battle.api.ws.event;

import static org.junit.jupiter.api.Assertions.assertFalse;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

final class BothScoresLockedEventProjectionTest {
    @Test
    void projectionContainsNoScoreValuesOrRecipientSensitiveFields() throws Exception {
        UUID accountId = UUID.randomUUID();
        ParticipantBothScoresLockedProjectionMapper.InternalBothScoresLocked source =
                new ParticipantBothScoresLockedProjectionMapper.InternalBothScoresLocked(
                        "1.0",
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        10,
                        OffsetDateTime.now(),
                        UUID.randomUUID(),
                        List.of(accountId, UUID.randomUUID()),
                        1,
                        OffsetDateTime.now(),
                        8,
                        7,
                        List.of(0.1),
                        3,
                        Map.of("email", "private@example.invalid"),
                        "private note");
        BothScoresLockedEvent event = new ParticipantBothScoresLockedProjectionMapper()
                .map(source, new ParticipantBothScoresLockedProjectionMapper.Recipient(accountId));
        String json = JsonMapper.builder().findAndAddModules().build().writeValueAsString(event);
        for (String field : List.of(
                "seatAScore", "seatBScore", "score", "vector", "strikeTotal", "privateIdentity", "reportNotes")) {
            assertFalse(json.contains("\"" + field + "\""));
        }
    }
}
