package com.minduel.battle.api.ws.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonTypeName;
import java.time.OffsetDateTime;
import java.util.UUID;

@JsonTypeName("BOTH_SCORES_LOCKED")
@JsonIgnoreProperties(ignoreUnknown = false)
public record BothScoresLockedEvent(
        String schemaVersion,
        UUID eventId,
        Type type,
        UUID battleId,
        long sequence,
        OffsetDateTime serverTime,
        UUID correlationId,
        Payload payload) {
    public BothScoresLockedEvent {
        if (schemaVersion == null
                || !schemaVersion.matches("^[1-9][0-9]*\\.[0-9]+$")
                || eventId == null
                || type != Type.BOTH_SCORES_LOCKED
                || battleId == null
                || sequence < 0
                || serverTime == null
                || correlationId == null
                || payload == null) {
            throw new IllegalArgumentException("Valid BOTH_SCORES_LOCKED event required");
        }
    }

    public enum Type {
        BOTH_SCORES_LOCKED
    }

    @JsonIgnoreProperties(ignoreUnknown = false)
    public record Payload(int roundNumber, OffsetDateTime lockedAt) {
        public Payload {
            if (roundNumber < 1 || roundNumber > 10 || lockedAt == null) {
                throw new IllegalArgumentException("Valid BOTH_SCORES_LOCKED payload required");
            }
        }
    }
}
