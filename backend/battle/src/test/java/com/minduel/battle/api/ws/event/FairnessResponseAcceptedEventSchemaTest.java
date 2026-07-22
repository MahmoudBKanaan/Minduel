package com.minduel.battle.api.ws.event;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

final class FairnessResponseAcceptedEventSchemaTest {
    private final JsonMapper mapper = JsonMapper.builder()
            .findAndAddModules()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .build();

    @Test
    void validatesSharedGoldenPayload() throws Exception {
        String json = Files.readString(findFixture());
        FairnessResponseAcceptedEvent event = mapper.readValue(json, FairnessResponseAcceptedEvent.class);
        assertEquals(FairnessResponseAcceptedEvent.Type.FAIRNESS_RESPONSE_ACCEPTED, event.type());
        assertEquals(
                FairnessResponseAcceptedEvent.Response.UNFAIR, event.payload().response());
        assertForbiddenFieldsAbsent(json);
    }

    @Test
    void participantProjectionExcludesStrikeAndRecipientSensitiveFields() throws Exception {
        UUID respondingAccount = UUID.randomUUID();
        ParticipantFairnessResponseAcceptedProjectionMapper.InternalFairnessResponseAccepted source =
                source(respondingAccount);
        FairnessResponseAcceptedEvent event = new ParticipantFairnessResponseAcceptedProjectionMapper()
                .map(source, new ParticipantFairnessResponseAcceptedProjectionMapper.Recipient(respondingAccount));
        assertForbiddenFieldsAbsent(mapper.writeValueAsString(event));
    }

    @Test
    void rejectsProjectionToNonRespondingParticipant() {
        assertThrows(SecurityException.class, () -> new ParticipantFairnessResponseAcceptedProjectionMapper()
                .map(
                        source(UUID.randomUUID()),
                        new ParticipantFairnessResponseAcceptedProjectionMapper.Recipient(UUID.randomUUID())));
    }

    private ParticipantFairnessResponseAcceptedProjectionMapper.InternalFairnessResponseAccepted source(
            UUID respondingAccount) {
        return new ParticipantFairnessResponseAcceptedProjectionMapper.InternalFairnessResponseAccepted(
                "1.0",
                UUID.randomUUID(),
                UUID.randomUUID(),
                12,
                OffsetDateTime.now(),
                UUID.randomUUID(),
                respondingAccount,
                1,
                FairnessResponseAcceptedEvent.Response.UNFAIR,
                OffsetDateTime.now(),
                true,
                6,
                List.of(0.2),
                Map.of("email", "private@example.invalid"),
                "private report note");
    }

    private void assertForbiddenFieldsAbsent(String json) {
        for (String field :
                List.of("strikeCreated", "strikeCount", "strikeTotal", "vector", "privateIdentity", "reportNotes")) {
            assertFalse(json.contains("\"" + field + "\""), field + " must be absent");
        }
    }

    private Path findFixture() {
        Path directory = Path.of(System.getProperty("user.dir")).toAbsolutePath();
        for (int depth = 0; depth < 6; depth++) {
            Path candidate = directory.resolve("contracts/websocket/examples/fairness-response-accepted.json");
            if (Files.exists(candidate)) return candidate;
            if (directory.getParent() != null) directory = directory.getParent();
        }
        throw new IllegalStateException("Shared fairness-response-accepted golden fixture not found");
    }
}
