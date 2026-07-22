package com.minduel.battle.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Immutable, versioned battle domain event hierarchy (KB D-017 / §14).
 *
 * <p>Every event carries a monotonic {@code sequence}, server {@code occurredAt}, schema version and
 * battle identity. Events are the append-only source for replay; they must not embed peer-private
 * scores before reveal or strike internals.
 */
public sealed interface BattleEvent
        permits BattleEvent.BattleCreated,
                BattleEvent.ControlConnected,
                BattleEvent.MediaConnected,
                BattleEvent.CompetitionSelected,
                BattleEvent.RoundsPrepared,
                BattleEvent.RoundStarted,
                BattleEvent.AnswerTurnStarted,
                BattleEvent.AnswerTurnCompleted,
                BattleEvent.PeerScoreLocked,
                BattleEvent.ScoresRevealed,
                BattleEvent.FairnessRecorded,
                BattleEvent.DiscussionStarted,
                BattleEvent.ReadinessRecorded,
                BattleEvent.RoundCompleted,
                BattleEvent.BattleFinalised,
                BattleEvent.BattleTerminated,
                BattleEvent.ParticipantLeft,
                BattleEvent.RecoveryEntered,
                BattleEvent.RecoveryCleared {

    /** Event schema version (major.minor). */
    String schemaVersion();

    UUID eventId();

    UUID battleId();

    long sequence();

    Instant occurredAt();

    UUID correlationId();

    String eventType();

    static void requireHeader(
            String schemaVersion,
            UUID eventId,
            UUID battleId,
            long sequence,
            Instant occurredAt,
            UUID correlationId) {
        Objects.requireNonNull(schemaVersion, "schemaVersion");
        if (!schemaVersion.matches("^[1-9][0-9]*\\.[0-9]+$")) {
            throw new IllegalArgumentException("schemaVersion must be major.minor");
        }
        Objects.requireNonNull(eventId, "eventId");
        Objects.requireNonNull(battleId, "battleId");
        Objects.requireNonNull(occurredAt, "occurredAt");
        Objects.requireNonNull(correlationId, "correlationId");
        if (sequence < 0) {
            throw new IllegalArgumentException("sequence must be non-negative");
        }
    }

    record BattleCreated(
            String schemaVersion,
            UUID eventId,
            UUID battleId,
            long sequence,
            Instant occurredAt,
            UUID correlationId,
            UUID matchReservationId,
            String language,
            UUID competitionVersionId,
            UUID accountAId,
            UUID accountBId)
            implements BattleEvent {
        public BattleCreated {
            requireHeader(schemaVersion, eventId, battleId, sequence, occurredAt, correlationId);
            Objects.requireNonNull(matchReservationId, "matchReservationId");
            Objects.requireNonNull(language, "language");
            Objects.requireNonNull(accountAId, "accountAId");
            Objects.requireNonNull(accountBId, "accountBId");
        }

        @Override
        public String eventType() {
            return "BATTLE_CREATED";
        }
    }

    record ControlConnected(
            String schemaVersion,
            UUID eventId,
            UUID battleId,
            long sequence,
            Instant occurredAt,
            UUID correlationId,
            UUID accountId)
            implements BattleEvent {
        public ControlConnected {
            requireHeader(schemaVersion, eventId, battleId, sequence, occurredAt, correlationId);
            Objects.requireNonNull(accountId, "accountId");
        }

        @Override
        public String eventType() {
            return "CONTROL_CONNECTED";
        }
    }

    record MediaConnected(
            String schemaVersion,
            UUID eventId,
            UUID battleId,
            long sequence,
            Instant occurredAt,
            UUID correlationId,
            UUID accountId)
            implements BattleEvent {
        public MediaConnected {
            requireHeader(schemaVersion, eventId, battleId, sequence, occurredAt, correlationId);
            Objects.requireNonNull(accountId, "accountId");
        }

        @Override
        public String eventType() {
            return "MEDIA_CONNECTED";
        }
    }

    record CompetitionSelected(
            String schemaVersion,
            UUID eventId,
            UUID battleId,
            long sequence,
            Instant occurredAt,
            UUID correlationId,
            UUID competitionVersionId)
            implements BattleEvent {
        public CompetitionSelected {
            requireHeader(schemaVersion, eventId, battleId, sequence, occurredAt, correlationId);
            Objects.requireNonNull(competitionVersionId, "competitionVersionId");
        }

        @Override
        public String eventType() {
            return "COMPETITION_SELECTED";
        }
    }

    record RoundsPrepared(
            String schemaVersion,
            UUID eventId,
            UUID battleId,
            long sequence,
            Instant occurredAt,
            UUID correlationId,
            int questionCount)
            implements BattleEvent {
        public RoundsPrepared {
            requireHeader(schemaVersion, eventId, battleId, sequence, occurredAt, correlationId);
            if (questionCount != 10) {
                throw new IllegalArgumentException("questionCount must be 10");
            }
        }

        @Override
        public String eventType() {
            return "ROUNDS_PREPARED";
        }
    }

    record RoundStarted(
            String schemaVersion,
            UUID eventId,
            UUID battleId,
            long sequence,
            Instant occurredAt,
            UUID correlationId,
            int roundNumber,
            UUID questionVersionId,
            ParticipantSeat firstSpeaker)
            implements BattleEvent {
        public RoundStarted {
            requireHeader(schemaVersion, eventId, battleId, sequence, occurredAt, correlationId);
            if (roundNumber < 1 || roundNumber > 10) {
                throw new IllegalArgumentException("roundNumber must be 1..10");
            }
            Objects.requireNonNull(questionVersionId, "questionVersionId");
            Objects.requireNonNull(firstSpeaker, "firstSpeaker");
        }

        @Override
        public String eventType() {
            return "ROUND_STARTED";
        }
    }

    record AnswerTurnStarted(
            String schemaVersion,
            UUID eventId,
            UUID battleId,
            long sequence,
            Instant occurredAt,
            UUID correlationId,
            int roundNumber,
            ParticipantSeat speaker,
            Instant answerDeadline)
            implements BattleEvent {
        public AnswerTurnStarted {
            requireHeader(schemaVersion, eventId, battleId, sequence, occurredAt, correlationId);
            Objects.requireNonNull(speaker, "speaker");
            Objects.requireNonNull(answerDeadline, "answerDeadline");
        }

        @Override
        public String eventType() {
            return "ANSWER_TURN_STARTED";
        }
    }

    record AnswerTurnCompleted(
            String schemaVersion,
            UUID eventId,
            UUID battleId,
            long sequence,
            Instant occurredAt,
            UUID correlationId,
            int roundNumber,
            ParticipantSeat speaker)
            implements BattleEvent {
        public AnswerTurnCompleted {
            requireHeader(schemaVersion, eventId, battleId, sequence, occurredAt, correlationId);
            Objects.requireNonNull(speaker, "speaker");
        }

        @Override
        public String eventType() {
            return "ANSWER_TURN_COMPLETED";
        }
    }

    /** Peer score locked without revealing value before both are locked. */
    record PeerScoreLocked(
            String schemaVersion,
            UUID eventId,
            UUID battleId,
            long sequence,
            Instant occurredAt,
            UUID correlationId,
            int roundNumber,
            UUID scorerAccountId,
            UUID scoredAccountId)
            implements BattleEvent {
        public PeerScoreLocked {
            requireHeader(schemaVersion, eventId, battleId, sequence, occurredAt, correlationId);
            Objects.requireNonNull(scorerAccountId, "scorerAccountId");
            Objects.requireNonNull(scoredAccountId, "scoredAccountId");
        }

        @Override
        public String eventType() {
            return "PEER_SCORE_LOCKED";
        }
    }

    /** Simultaneous reveal of received scores (values may be included after both locked). */
    record ScoresRevealed(
            String schemaVersion,
            UUID eventId,
            UUID battleId,
            long sequence,
            Instant occurredAt,
            UUID correlationId,
            int roundNumber,
            int scoreForSeatA,
            int scoreForSeatB)
            implements BattleEvent {
        public ScoresRevealed {
            requireHeader(schemaVersion, eventId, battleId, sequence, occurredAt, correlationId);
            if (scoreForSeatA < 0 || scoreForSeatA > 10 || scoreForSeatB < 0 || scoreForSeatB > 10) {
                throw new IllegalArgumentException("scores must be 0..10");
            }
        }

        @Override
        public String eventType() {
            return "SCORES_REVEALED";
        }
    }

    record FairnessRecorded(
            String schemaVersion,
            UUID eventId,
            UUID battleId,
            long sequence,
            Instant occurredAt,
            UUID correlationId,
            int roundNumber,
            UUID respondentAccountId,
            BattleCommand.FairnessVerdict verdict)
            implements BattleEvent {
        public FairnessRecorded {
            requireHeader(schemaVersion, eventId, battleId, sequence, occurredAt, correlationId);
            Objects.requireNonNull(respondentAccountId, "respondentAccountId");
            Objects.requireNonNull(verdict, "verdict");
        }

        @Override
        public String eventType() {
            return "FAIRNESS_RECORDED";
        }
    }

    record DiscussionStarted(
            String schemaVersion,
            UUID eventId,
            UUID battleId,
            long sequence,
            Instant occurredAt,
            UUID correlationId,
            int roundNumber)
            implements BattleEvent {
        public DiscussionStarted {
            requireHeader(schemaVersion, eventId, battleId, sequence, occurredAt, correlationId);
        }

        @Override
        public String eventType() {
            return "DISCUSSION_STARTED";
        }
    }

    record ReadinessRecorded(
            String schemaVersion,
            UUID eventId,
            UUID battleId,
            long sequence,
            Instant occurredAt,
            UUID correlationId,
            int roundNumber,
            UUID accountId)
            implements BattleEvent {
        public ReadinessRecorded {
            requireHeader(schemaVersion, eventId, battleId, sequence, occurredAt, correlationId);
            Objects.requireNonNull(accountId, "accountId");
        }

        @Override
        public String eventType() {
            return "READINESS_RECORDED";
        }
    }

    record RoundCompleted(
            String schemaVersion,
            UUID eventId,
            UUID battleId,
            long sequence,
            Instant occurredAt,
            UUID correlationId,
            int roundNumber)
            implements BattleEvent {
        public RoundCompleted {
            requireHeader(schemaVersion, eventId, battleId, sequence, occurredAt, correlationId);
        }

        @Override
        public String eventType() {
            return "ROUND_COMPLETED";
        }
    }

    record BattleFinalised(
            String schemaVersion,
            UUID eventId,
            UUID battleId,
            long sequence,
            Instant occurredAt,
            UUID correlationId)
            implements BattleEvent {
        public BattleFinalised {
            requireHeader(schemaVersion, eventId, battleId, sequence, occurredAt, correlationId);
        }

        @Override
        public String eventType() {
            return "BATTLE_FINALISED";
        }
    }

    record BattleTerminated(
            String schemaVersion,
            UUID eventId,
            UUID battleId,
            long sequence,
            Instant occurredAt,
            UUID correlationId,
            String reasonCode)
            implements BattleEvent {
        public BattleTerminated {
            requireHeader(schemaVersion, eventId, battleId, sequence, occurredAt, correlationId);
            Objects.requireNonNull(reasonCode, "reasonCode");
        }

        @Override
        public String eventType() {
            return "BATTLE_TERMINATED";
        }
    }

    record ParticipantLeft(
            String schemaVersion,
            UUID eventId,
            UUID battleId,
            long sequence,
            Instant occurredAt,
            UUID correlationId,
            UUID accountId,
            BattleCommand.LeaveReason reason)
            implements BattleEvent {
        public ParticipantLeft {
            requireHeader(schemaVersion, eventId, battleId, sequence, occurredAt, correlationId);
            Objects.requireNonNull(accountId, "accountId");
            Objects.requireNonNull(reason, "reason");
        }

        @Override
        public String eventType() {
            return "PARTICIPANT_LEFT";
        }
    }

    record RecoveryEntered(
            String schemaVersion,
            UUID eventId,
            UUID battleId,
            long sequence,
            Instant occurredAt,
            UUID correlationId)
            implements BattleEvent {
        public RecoveryEntered {
            requireHeader(schemaVersion, eventId, battleId, sequence, occurredAt, correlationId);
        }

        @Override
        public String eventType() {
            return "RECOVERY_ENTERED";
        }
    }

    record RecoveryCleared(
            String schemaVersion,
            UUID eventId,
            UUID battleId,
            long sequence,
            Instant occurredAt,
            UUID correlationId,
            BattleState resumedState)
            implements BattleEvent {
        public RecoveryCleared {
            requireHeader(schemaVersion, eventId, battleId, sequence, occurredAt, correlationId);
            Objects.requireNonNull(resumedState, "resumedState");
        }

        @Override
        public String eventType() {
            return "RECOVERY_CLEARED";
        }
    }
}
