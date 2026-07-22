package com.minduel.battle.api.ws.command;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonTypeName;
import java.time.OffsetDateTime;
import java.util.UUID;

@JsonTypeName("ACK")
@JsonIgnoreProperties(ignoreUnknown = false)
public record AckCommand(
        String schemaVersion,
        UUID clientCommandId,
        Type type,
        UUID battleId,
        long expectedSequence,
        OffsetDateTime sentAt,
        Payload payload) {
    public AckCommand {
        if (schemaVersion == null
                || !schemaVersion.matches("^[1-9][0-9]*\\.[0-9]+$")
                || clientCommandId == null
                || type != Type.ACK
                || battleId == null
                || expectedSequence < 0
                || sentAt == null
                || payload == null) {
            throw new IllegalArgumentException("Valid ACK envelope required");
        }
    }

    public enum Type {
        ACK
    }

    @JsonIgnoreProperties(ignoreUnknown = false)
    public record Payload(long acknowledgedSequence) {
        public Payload {
            if (acknowledgedSequence < 0) {
                throw new IllegalArgumentException("Valid ACK payload required");
            }
        }
    }
}
