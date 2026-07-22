package com.minduel.battle.api.ws.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonTypeName;
import java.time.OffsetDateTime;
import java.util.UUID;

@JsonTypeName("MEDIA_GRANT_READY")
@JsonIgnoreProperties(ignoreUnknown = false)
public record MediaGrantReadyEvent(
        String schemaVersion,
        UUID eventId,
        Type type,
        UUID battleId,
        long sequence,
        OffsetDateTime serverTime,
        UUID correlationId,
        Payload payload) {
    public MediaGrantReadyEvent {
        if (schemaVersion == null
                || !schemaVersion.matches("^[1-9][0-9]*\\.[0-9]+$")
                || eventId == null
                || type != Type.MEDIA_GRANT_READY
                || battleId == null
                || sequence < 0
                || serverTime == null
                || correlationId == null
                || payload == null
                || !battleId.equals(payload.battleId())) {
            throw new IllegalArgumentException("Valid MEDIA_GRANT_READY event required");
        }
    }

    public enum Type {
        MEDIA_GRANT_READY
    }

    @JsonIgnoreProperties(ignoreUnknown = false)
    public record Payload(UUID battleId, boolean grantAvailable, OffsetDateTime expiresAt) {
        public Payload {
            if (battleId == null || expiresAt == null) {
                throw new IllegalArgumentException("Valid MEDIA_GRANT_READY payload required");
            }
        }
    }
}
