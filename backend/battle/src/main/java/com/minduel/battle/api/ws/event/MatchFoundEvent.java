package com.minduel.battle.api.ws.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonTypeName;
import java.time.OffsetDateTime;
import java.util.UUID;

@JsonTypeName("MATCH_FOUND")
@JsonIgnoreProperties(ignoreUnknown = false)
public record MatchFoundEvent(
        String schemaVersion,
        UUID eventId,
        Type type,
        UUID battleId,
        long sequence,
        OffsetDateTime serverTime,
        UUID correlationId,
        Payload payload) {
    public MatchFoundEvent {
        if (schemaVersion == null
                || !schemaVersion.matches("^[1-9][0-9]*\\.[0-9]+$")
                || eventId == null
                || type != Type.MATCH_FOUND
                || battleId == null
                || sequence < 0
                || serverTime == null
                || correlationId == null
                || payload == null) {
            throw new IllegalArgumentException("Valid MATCH_FOUND event required");
        }
    }

    public enum Type {
        MATCH_FOUND
    }

    public enum Mode {
        RANDOM,
        COMPETITION
    }

    @JsonIgnoreProperties(ignoreUnknown = false)
    public record Payload(
            UUID matchId,
            SafeOpponent safeOpponent,
            OffsetDateTime leaseExpiresAt,
            Mode mode,
            UUID competitionVersionId) {
        public Payload {
            if (matchId == null
                    || safeOpponent == null
                    || leaseExpiresAt == null
                    || mode == null
                    || (mode == Mode.COMPETITION && competitionVersionId == null)) {
                throw new IllegalArgumentException("Valid MATCH_FOUND payload required");
            }
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = false)
    public record SafeOpponent(UUID participantId, String alias, String avatarId) {
        public SafeOpponent {
            if (participantId == null
                    || alias == null
                    || alias.isBlank()
                    || alias.length() > 40
                    || avatarId == null
                    || avatarId.isBlank()
                    || avatarId.length() > 100) {
                throw new IllegalArgumentException("Safe opponent required");
            }
        }
    }
}
