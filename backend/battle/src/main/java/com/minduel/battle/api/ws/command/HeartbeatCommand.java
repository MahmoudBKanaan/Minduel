package com.minduel.battle.api.ws.command;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonTypeName;
import java.time.OffsetDateTime;
import java.util.UUID;

@JsonTypeName("HEARTBEAT")
@JsonIgnoreProperties(ignoreUnknown = false)
public record HeartbeatCommand(
        String schemaVersion,
        UUID clientCommandId,
        Type type,
        UUID battleId,
        long expectedSequence,
        OffsetDateTime sentAt,
        Payload payload) {
    public HeartbeatCommand {
        if (schemaVersion == null
                || !schemaVersion.matches("^[1-9][0-9]*\\.[0-9]+$")
                || clientCommandId == null
                || type != Type.HEARTBEAT
                || battleId == null
                || expectedSequence < 0
                || sentAt == null
                || payload == null) {
            throw new IllegalArgumentException("Valid HEARTBEAT envelope required");
        }
    }

    public enum Type {
        HEARTBEAT
    }

    public enum ClientState {
        ACTIVE,
        BACKGROUND,
        RECONNECTING
    }

    @JsonIgnoreProperties(ignoreUnknown = false)
    public record Payload(long lastReceivedSequence, ClientState clientState) {
        public Payload {
            if (lastReceivedSequence < 0 || clientState == null) {
                throw new IllegalArgumentException("Valid HEARTBEAT payload required");
            }
        }
    }
}
