package com.minduel.battle.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Sealed hierarchy of server-authoritative battle commands (KB D-017 / §14).
 *
 * <p>Every command carries the authenticated actor, battle id, client command id (idempotency),
 * expected aggregate sequence, and server receive timestamp. Clients submit; the server validates
 * state and applies effects.
 */
public sealed interface BattleCommand
        permits BattleCommand.ConnectControl,
                BattleCommand.ConnectMedia,
                BattleCommand.CastCompetitionVote,
                BattleCommand.AnswerStarted,
                BattleCommand.AnswerCompleted,
                BattleCommand.SubmitPeerScore,
                BattleCommand.SubmitFairnessResponse,
                BattleCommand.DiscussionReady,
                BattleCommand.NextRoundReady,
                BattleCommand.LeaveBattle,
                BattleCommand.Heartbeat {

    UUID actorAccountId();

    UUID battleId();

    UUID clientCommandId();

    long expectedSequence();

    Instant receivedAt();

    /** Validates common envelope fields; used by permits constructors. */
    static void requireEnvelope(
            UUID actorAccountId,
            UUID battleId,
            UUID clientCommandId,
            long expectedSequence,
            Instant receivedAt) {
        Objects.requireNonNull(actorAccountId, "actorAccountId");
        Objects.requireNonNull(battleId, "battleId");
        Objects.requireNonNull(clientCommandId, "clientCommandId");
        Objects.requireNonNull(receivedAt, "receivedAt");
        if (expectedSequence < 0) {
            throw new IllegalArgumentException("expectedSequence must be non-negative");
        }
    }

    record ConnectControl(
            UUID actorAccountId,
            UUID battleId,
            UUID clientCommandId,
            long expectedSequence,
            Instant receivedAt)
            implements BattleCommand {
        public ConnectControl {
            requireEnvelope(actorAccountId, battleId, clientCommandId, expectedSequence, receivedAt);
        }
    }

    record ConnectMedia(
            UUID actorAccountId,
            UUID battleId,
            UUID clientCommandId,
            long expectedSequence,
            Instant receivedAt)
            implements BattleCommand {
        public ConnectMedia {
            requireEnvelope(actorAccountId, battleId, clientCommandId, expectedSequence, receivedAt);
        }
    }

    record CastCompetitionVote(
            UUID actorAccountId,
            UUID battleId,
            UUID clientCommandId,
            long expectedSequence,
            Instant receivedAt,
            UUID competitionVersionId)
            implements BattleCommand {
        public CastCompetitionVote {
            requireEnvelope(actorAccountId, battleId, clientCommandId, expectedSequence, receivedAt);
            Objects.requireNonNull(competitionVersionId, "competitionVersionId");
        }
    }

    record AnswerStarted(
            UUID actorAccountId,
            UUID battleId,
            UUID clientCommandId,
            long expectedSequence,
            Instant receivedAt,
            int roundNumber,
            UUID answerTurnId)
            implements BattleCommand {
        public AnswerStarted {
            requireEnvelope(actorAccountId, battleId, clientCommandId, expectedSequence, receivedAt);
            if (roundNumber < 1 || roundNumber > 10) {
                throw new IllegalArgumentException("roundNumber must be 1..10");
            }
            Objects.requireNonNull(answerTurnId, "answerTurnId");
        }
    }

    record AnswerCompleted(
            UUID actorAccountId,
            UUID battleId,
            UUID clientCommandId,
            long expectedSequence,
            Instant receivedAt,
            int roundNumber,
            UUID answerTurnId)
            implements BattleCommand {
        public AnswerCompleted {
            requireEnvelope(actorAccountId, battleId, clientCommandId, expectedSequence, receivedAt);
            if (roundNumber < 1 || roundNumber > 10) {
                throw new IllegalArgumentException("roundNumber must be 1..10");
            }
            Objects.requireNonNull(answerTurnId, "answerTurnId");
        }
    }

    record SubmitPeerScore(
            UUID actorAccountId,
            UUID battleId,
            UUID clientCommandId,
            long expectedSequence,
            Instant receivedAt,
            int roundNumber,
            UUID scoredAccountId,
            int score)
            implements BattleCommand {
        public SubmitPeerScore {
            requireEnvelope(actorAccountId, battleId, clientCommandId, expectedSequence, receivedAt);
            if (roundNumber < 1 || roundNumber > 10) {
                throw new IllegalArgumentException("roundNumber must be 1..10");
            }
            Objects.requireNonNull(scoredAccountId, "scoredAccountId");
            if (score < 0 || score > 10) {
                throw new IllegalArgumentException("score must be 0..10");
            }
            if (actorAccountId.equals(scoredAccountId)) {
                throw new IllegalArgumentException("cannot score self");
            }
        }
    }

    record SubmitFairnessResponse(
            UUID actorAccountId,
            UUID battleId,
            UUID clientCommandId,
            long expectedSequence,
            Instant receivedAt,
            int roundNumber,
            FairnessVerdict verdict)
            implements BattleCommand {
        public SubmitFairnessResponse {
            requireEnvelope(actorAccountId, battleId, clientCommandId, expectedSequence, receivedAt);
            if (roundNumber < 1 || roundNumber > 10) {
                throw new IllegalArgumentException("roundNumber must be 1..10");
            }
            Objects.requireNonNull(verdict, "verdict");
        }
    }

    record DiscussionReady(
            UUID actorAccountId,
            UUID battleId,
            UUID clientCommandId,
            long expectedSequence,
            Instant receivedAt,
            int roundNumber)
            implements BattleCommand {
        public DiscussionReady {
            requireEnvelope(actorAccountId, battleId, clientCommandId, expectedSequence, receivedAt);
            if (roundNumber < 1 || roundNumber > 10) {
                throw new IllegalArgumentException("roundNumber must be 1..10");
            }
        }
    }

    record NextRoundReady(
            UUID actorAccountId,
            UUID battleId,
            UUID clientCommandId,
            long expectedSequence,
            Instant receivedAt,
            int completedRoundNumber)
            implements BattleCommand {
        public NextRoundReady {
            requireEnvelope(actorAccountId, battleId, clientCommandId, expectedSequence, receivedAt);
            if (completedRoundNumber < 1 || completedRoundNumber > 10) {
                throw new IllegalArgumentException("completedRoundNumber must be 1..10");
            }
        }
    }

    record LeaveBattle(
            UUID actorAccountId,
            UUID battleId,
            UUID clientCommandId,
            long expectedSequence,
            Instant receivedAt,
            LeaveReason reason)
            implements BattleCommand {
        public LeaveBattle {
            requireEnvelope(actorAccountId, battleId, clientCommandId, expectedSequence, receivedAt);
            Objects.requireNonNull(reason, "reason");
        }
    }

    record Heartbeat(
            UUID actorAccountId,
            UUID battleId,
            UUID clientCommandId,
            long expectedSequence,
            Instant receivedAt,
            int lastAppliedSequence)
            implements BattleCommand {
        public Heartbeat {
            requireEnvelope(actorAccountId, battleId, clientCommandId, expectedSequence, receivedAt);
            if (lastAppliedSequence < 0) {
                throw new IllegalArgumentException("lastAppliedSequence must be non-negative");
            }
        }
    }

    enum FairnessVerdict {
        FAIR,
        UNFAIR,
        NO_RESPONSE
    }

    enum LeaveReason {
        USER_LEFT,
        SAFETY,
        UNRESPONSIVE,
        MEDIA_FAILURE
    }
}
