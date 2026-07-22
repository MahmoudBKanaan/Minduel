package com.minduel.battle.api.ws.event;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

final class MatchReleasedEventProjectionTest {
    private final JsonMapper mapper = JsonMapper.builder().findAndAddModules().build();

    @Test
    void mapsOnlyAuthorisedReleaseFields() throws Exception {
        UUID accountId = UUID.randomUUID();
        ParticipantMatchReleasedProjectionMapper.InternalMatchReleased source = source(accountId);
        MatchReleasedEvent event = new ParticipantMatchReleasedProjectionMapper()
                .map(source, new ParticipantMatchReleasedProjectionMapper.Recipient(accountId));
        assertEquals(MatchReleasedEvent.Reason.EXPIRED, event.payload().reason());
        String json = mapper.writeValueAsString(event);
        for (String field : List.of("vector", "strikeTotal", "privateIdentity", "reportNotes")) {
            assertFalse(json.contains("\"" + field + "\""));
        }
    }

    @Test
    void rejectsAnotherRecipient() {
        assertThrows(SecurityException.class, () -> new ParticipantMatchReleasedProjectionMapper()
                .map(
                        source(UUID.randomUUID()),
                        new ParticipantMatchReleasedProjectionMapper.Recipient(UUID.randomUUID())));
    }

    private ParticipantMatchReleasedProjectionMapper.InternalMatchReleased source(UUID accountId) {
        return new ParticipantMatchReleasedProjectionMapper.InternalMatchReleased(
                "1.0",
                UUID.randomUUID(),
                UUID.randomUUID(),
                2,
                OffsetDateTime.now(),
                UUID.randomUUID(),
                accountId,
                UUID.randomUUID(),
                MatchReleasedEvent.Reason.EXPIRED,
                OffsetDateTime.now().plusSeconds(30),
                List.of(0.1),
                8,
                Map.of("email", "private@example.invalid"),
                "private note");
    }
}
