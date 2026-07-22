package com.minduel.battle.api.ws.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.time.OffsetDateTime;
import java.util.UUID;

@JsonIgnoreProperties(ignoreUnknown = false)
public record StateSnapshotEvent(
        String schemaVersion,
        UUID eventId,
        Type type,
        UUID battleId,
        long sequence,
        OffsetDateTime serverTime,
        UUID correlationId,
        Payload payload) {
    public StateSnapshotEvent {
        if (schemaVersion == null
                || !schemaVersion.matches("^[1-9][0-9]*\\.[0-9]+$")
                || eventId == null
                || type != Type.STATE_SNAPSHOT
                || battleId == null
                || sequence < 0
                || serverTime == null
                || correlationId == null
                || payload == null
                || !battleId.equals(payload.battle().battleId())
                || sequence != payload.currentSequence()) {
            throw new IllegalArgumentException("Valid authoritative STATE_SNAPSHOT event required");
        }
    }

    public enum Type {
        STATE_SNAPSHOT
    }

    public enum State {
        LOBBY,
        ACTIVE,
        SCORING,
        COMPLETED,
        CANCELLED
    }

    public enum Phase {
        QUESTION,
        ANSWER,
        SCORING,
        FAIRNESS,
        DISCUSSION,
        COMPLETED
    }

    public enum RevealState {
        NOT_SUBMITTED,
        OWN_SUBMITTED,
        BOTH_LOCKED,
        REVEALED
    }

    @JsonIgnoreProperties(ignoreUnknown = false)
    public record Payload(
            Battle battle,
            long currentSequence,
            State state,
            Round round,
            Deadlines deadlines,
            ParticipantScores participantScores) {
        public Payload {
            if (battle == null
                    || currentSequence < 0
                    || state == null
                    || deadlines == null
                    || participantScores == null) throw new IllegalArgumentException("Snapshot payload required");
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = false)
    public record Battle(UUID battleId, Participant participant, Opponent opponent) {
        public Battle {
            if (battleId == null || participant == null || opponent == null)
                throw new IllegalArgumentException("Battle projection required");
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = false)
    public record Participant(UUID participantId, boolean ready, boolean connected, boolean submittedCurrentAction) {
        public Participant {
            if (participantId == null) throw new IllegalArgumentException("Participant required");
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = false)
    public record Opponent(UUID participantId, String alias, String avatarId, boolean ready, boolean connected) {
        public Opponent {
            if (participantId == null
                    || alias == null
                    || alias.length() < 3
                    || alias.length() > 30
                    || avatarId == null
                    || avatarId.isBlank()
                    || avatarId.length() > 100) {
                throw new IllegalArgumentException("Safe opponent required");
            }
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = false)
    public record Round(int roundNumber, Phase phase) {
        public Round {
            if (roundNumber < 1 || roundNumber > 10 || phase == null)
                throw new IllegalArgumentException("Valid round required");
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = false)
    public record Deadlines(
            OffsetDateTime currentDeadline,
            OffsetDateTime warningAt,
            OffsetDateTime softDeadline,
            OffsetDateTime maximumDeadline) {}

    @JsonIgnoreProperties(ignoreUnknown = false)
    public record ParticipantScores(
            RevealState revealState, Integer ownSubmittedScore, UUID receivedScoreId, Integer receivedScore) {
        public ParticipantScores {
            if (revealState == null
                    || invalidScore(ownSubmittedScore)
                    || invalidScore(receivedScore)
                    || (revealState != RevealState.REVEALED && (receivedScoreId != null || receivedScore != null))) {
                throw new IllegalArgumentException("Participant-specific score projection required");
            }
        }

        private static boolean invalidScore(Integer score) {
            return score != null && (score < 0 || score > 10);
        }
    }
}
