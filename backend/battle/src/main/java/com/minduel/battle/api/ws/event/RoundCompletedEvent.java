package com.minduel.battle.api.ws.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonTypeName;
import java.time.OffsetDateTime;
import java.util.UUID;

@JsonTypeName("ROUND_COMPLETED")
@JsonIgnoreProperties(ignoreUnknown = false)
public record RoundCompletedEvent(
        String schemaVersion,
        UUID eventId,
        Type type,
        UUID battleId,
        long sequence,
        OffsetDateTime serverTime,
        UUID correlationId,
        Payload payload) {
    public RoundCompletedEvent {
        if (schemaVersion == null
                || !schemaVersion.matches("^[1-9][0-9]*\\.[0-9]+$")
                || eventId == null
                || type != Type.ROUND_COMPLETED
                || battleId == null
                || sequence < 0
                || serverTime == null
                || correlationId == null
                || payload == null) {
            throw new IllegalArgumentException("Valid ROUND_COMPLETED event required");
        }
    }

    public enum Type {
        ROUND_COMPLETED
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonIgnoreProperties(ignoreUnknown = false)
    public record Payload(int roundNumber, OffsetDateTime completedAt, Integer nextRoundNumber) {
        public Payload {
            if (roundNumber < 1
                    || roundNumber > 10
                    || completedAt == null
                    || (nextRoundNumber != null && (roundNumber == 10 || nextRoundNumber != roundNumber + 1))) {
                throw new IllegalArgumentException("Valid sequential round completion required");
            }
        }
    }
}
