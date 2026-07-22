package com.minduel.battle.api.ws.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.time.OffsetDateTime;
import java.util.UUID;

@JsonIgnoreProperties(ignoreUnknown = false)
public record BattleTerminatedEvent(
        String schemaVersion,
        UUID eventId,
        Type type,
        UUID battleId,
        long sequence,
        OffsetDateTime serverTime,
        UUID correlationId,
        Payload payload) {
    public BattleTerminatedEvent {
        if (schemaVersion == null
                || !schemaVersion.matches("^[1-9][0-9]*\\.[0-9]+$")
                || eventId == null
                || type != Type.BATTLE_TERMINATED
                || battleId == null
                || sequence < 0
                || serverTime == null
                || correlationId == null
                || payload == null) {
            throw new IllegalArgumentException("Valid BATTLE_TERMINATED event required");
        }
    }

    public enum Type {
        BATTLE_TERMINATED
    }

    public enum Reason {
        COMPLETED,
        USER_EXIT,
        SAFETY,
        TECHNICAL,
        DISCONNECT,
        MODERATION,
        SYSTEM
    }

    public enum ResultStatus {
        NOT_AVAILABLE,
        PENDING,
        READY
    }

    @JsonIgnoreProperties(ignoreUnknown = false)
    public record Payload(
            Reason reason,
            OffsetDateTime terminatedAt,
            ResultStatus resultStatus,
            boolean reportAllowed,
            boolean experienceAwarded) {
        public Payload {
            if (reason == null
                    || terminatedAt == null
                    || resultStatus == null
                    || (experienceAwarded && (reason != Reason.COMPLETED || resultStatus != ResultStatus.READY))) {
                throw new IllegalArgumentException("Experience requires an ordinary completed result that is ready");
            }
        }
    }
}
