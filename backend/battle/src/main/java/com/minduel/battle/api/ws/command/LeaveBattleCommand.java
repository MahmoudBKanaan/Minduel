package com.minduel.battle.api.ws.command;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonTypeName;
import java.time.OffsetDateTime;
import java.util.UUID;

@JsonTypeName("LEAVE_BATTLE")
@JsonIgnoreProperties(ignoreUnknown = false)
public record LeaveBattleCommand(
        String schemaVersion,
        UUID clientCommandId,
        Type type,
        UUID battleId,
        long expectedSequence,
        OffsetDateTime sentAt,
        Payload payload) {
    public LeaveBattleCommand {
        if (schemaVersion == null
                || !schemaVersion.matches("^[1-9][0-9]*\\.[0-9]+$")
                || clientCommandId == null
                || type != Type.LEAVE_BATTLE
                || battleId == null
                || expectedSequence < 0
                || sentAt == null
                || payload == null) {
            throw new IllegalArgumentException("Valid LEAVE_BATTLE envelope required");
        }
    }

    public enum Type {
        LEAVE_BATTLE
    }

    public enum Reason {
        USER_EXIT,
        SAFETY,
        TECHNICAL
    }

    @JsonIgnoreProperties(ignoreUnknown = false)
    public record Payload(Reason reason, boolean reportIntent) {
        public Payload {
            if (reason == null) {
                throw new IllegalArgumentException("Valid LEAVE_BATTLE payload required");
            }
        }
    }
}
