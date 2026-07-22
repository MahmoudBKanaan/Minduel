package com.minduel.battle.api.ws.command;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonTypeName;
import java.time.OffsetDateTime;
import java.util.UUID;

@JsonTypeName("NEXT_ROUND_READY")
@JsonIgnoreProperties(ignoreUnknown = false)
public record NextRoundReadyCommand(
        String schemaVersion,
        UUID clientCommandId,
        Type type,
        UUID battleId,
        long expectedSequence,
        OffsetDateTime sentAt,
        Payload payload) {
    public NextRoundReadyCommand {
        if (schemaVersion == null
                || !schemaVersion.matches("^[1-9][0-9]*\\.[0-9]+$")
                || clientCommandId == null
                || type != Type.NEXT_ROUND_READY
                || battleId == null
                || expectedSequence < 0
                || sentAt == null
                || payload == null) {
            throw new IllegalArgumentException("Valid NEXT_ROUND_READY envelope required");
        }
    }

    public enum Type {
        NEXT_ROUND_READY
    }

    @JsonIgnoreProperties(ignoreUnknown = false)
    public record Payload(int roundNumber, boolean ready) {
        public Payload {
            if (roundNumber < 1 || roundNumber > 10) {
                throw new IllegalArgumentException("Valid NEXT_ROUND_READY payload required");
            }
        }
    }
}
