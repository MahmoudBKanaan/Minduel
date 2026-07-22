package com.minduel.battle.api.ws.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonTypeName;
import java.time.OffsetDateTime;
import java.util.UUID;

@JsonTypeName("FAIRNESS_RESPONSE_ACCEPTED")
@JsonIgnoreProperties(ignoreUnknown = false)
public record FairnessResponseAcceptedEvent(
        String schemaVersion,
        UUID eventId,
        Type type,
        UUID battleId,
        long sequence,
        OffsetDateTime serverTime,
        UUID correlationId,
        Payload payload) {
    public FairnessResponseAcceptedEvent {
        if (schemaVersion == null
                || !schemaVersion.matches("^[1-9][0-9]*\\.[0-9]+$")
                || eventId == null
                || type != Type.FAIRNESS_RESPONSE_ACCEPTED
                || battleId == null
                || sequence < 0
                || serverTime == null
                || correlationId == null
                || payload == null) {
            throw new IllegalArgumentException("Valid FAIRNESS_RESPONSE_ACCEPTED event required");
        }
    }

    public enum Type {
        FAIRNESS_RESPONSE_ACCEPTED
    }

    public enum Response {
        FAIR,
        UNFAIR
    }

    @JsonIgnoreProperties(ignoreUnknown = false)
    public record Payload(int roundNumber, Response response, OffsetDateTime acceptedAt) {
        public Payload {
            if (roundNumber < 1 || roundNumber > 10 || response == null || acceptedAt == null) {
                throw new IllegalArgumentException("Valid FAIRNESS_RESPONSE_ACCEPTED payload required");
            }
        }
    }
}
