package com.minduel.battle.api.ws.command;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonTypeName;
import java.time.OffsetDateTime;
import java.util.UUID;

@JsonTypeName("COMPETITION_VOTE")
@JsonIgnoreProperties(ignoreUnknown = false)
public record CompetitionVoteCommand(
        String schemaVersion,
        UUID clientCommandId,
        Type type,
        UUID battleId,
        long expectedSequence,
        OffsetDateTime sentAt,
        Payload payload) {
    public CompetitionVoteCommand {
        if (schemaVersion == null
                || !schemaVersion.matches("^[1-9][0-9]*\\.[0-9]+$")
                || clientCommandId == null
                || type != Type.COMPETITION_VOTE
                || battleId == null
                || expectedSequence < 0
                || sentAt == null
                || payload == null) {
            throw new IllegalArgumentException("Valid COMPETITION_VOTE envelope required");
        }
    }

    public enum Type {
        COMPETITION_VOTE
    }

    @JsonIgnoreProperties(ignoreUnknown = false)
    public record Payload(UUID competitionVersionId, long optionSetVersion) {
        public Payload {
            if (competitionVersionId == null || optionSetVersion < 0) {
                throw new IllegalArgumentException("Valid COMPETITION_VOTE payload required");
            }
        }
    }
}
