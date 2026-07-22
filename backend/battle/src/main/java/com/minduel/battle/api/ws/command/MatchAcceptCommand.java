package com.minduel.battle.api.ws.command;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonTypeName;
import java.time.OffsetDateTime;
import java.util.UUID;

@JsonTypeName("MATCH_ACCEPT")
@JsonIgnoreProperties(ignoreUnknown = false)
public record MatchAcceptCommand(
        String schemaVersion,
        UUID clientCommandId,
        Type type,
        UUID battleId,
        long expectedSequence,
        OffsetDateTime sentAt,
        Payload payload) {
    public MatchAcceptCommand {
        if (schemaVersion == null
                || !schemaVersion.matches("^[1-9][0-9]*\\.[0-9]+$")
                || clientCommandId == null
                || type != Type.MATCH_ACCEPT
                || battleId == null
                || expectedSequence < 0
                || sentAt == null
                || payload == null) {
            throw new IllegalArgumentException("Valid MATCH_ACCEPT envelope required");
        }
    }

    public enum Type {
        MATCH_ACCEPT
    }

    @JsonIgnoreProperties(ignoreUnknown = false)
    public record Payload(Decision decision, UUID matchId, long expectedLeaseVersion) {
        public Payload {
            if (decision == null || matchId == null || expectedLeaseVersion < 0) {
                throw new IllegalArgumentException("Valid MATCH_ACCEPT payload required");
            }
        }
    }

    public enum Decision {
        ACCEPT,
        DECLINE
    }
}
