package com.minduel.battle.api.ws.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonTypeName;
import java.time.OffsetDateTime;
import java.util.UUID;

@JsonTypeName("MATCH_RELEASED")
@JsonIgnoreProperties(ignoreUnknown = false)
public record MatchReleasedEvent(
        String schemaVersion,
        UUID eventId,
        Type type,
        UUID battleId,
        long sequence,
        OffsetDateTime serverTime,
        UUID correlationId,
        Payload payload) {
    public MatchReleasedEvent {
        if (schemaVersion == null
                || !schemaVersion.matches("^[1-9][0-9]*\\.[0-9]+$")
                || eventId == null
                || type != Type.MATCH_RELEASED
                || battleId == null
                || sequence < 0
                || serverTime == null
                || correlationId == null
                || payload == null) {
            throw new IllegalArgumentException("Valid MATCH_RELEASED event required");
        }
    }

    public enum Type {
        MATCH_RELEASED
    }

    public enum Reason {
        DECLINED,
        EXPIRED,
        INVALIDATED
    }

    @JsonIgnoreProperties(ignoreUnknown = false)
    public record Payload(UUID matchId, Reason reason, OffsetDateTime cooldownUntil) {
        public Payload {
            if (matchId == null || reason == null) {
                throw new IllegalArgumentException("Valid MATCH_RELEASED payload required");
            }
        }
    }
}
