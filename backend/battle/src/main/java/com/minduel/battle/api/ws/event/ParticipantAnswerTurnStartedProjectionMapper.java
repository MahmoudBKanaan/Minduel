package com.minduel.battle.api.ws.event;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class ParticipantAnswerTurnStartedProjectionMapper {
    public AnswerTurnStartedEvent map(InternalAnswerTurnStarted source, Recipient recipient) {
        if (source == null
                || recipient == null
                || !source.participantAccountIds().contains(recipient.accountId())) {
            throw new SecurityException("Answer turn recipient is not authorised");
        }
        return new AnswerTurnStartedEvent(
                source.schemaVersion(),
                source.eventId(),
                AnswerTurnStartedEvent.Type.ANSWER_TURN_STARTED,
                source.battleId(),
                source.sequence(),
                source.serverTime(),
                source.correlationId(),
                new AnswerTurnStartedEvent.Payload(
                        source.roundNumber(),
                        source.answerTurnId(),
                        source.speakerSeat(),
                        source.deadline(),
                        source.warningAt()));
    }

    public record Recipient(UUID accountId) {
        public Recipient {
            if (accountId == null) throw new IllegalArgumentException("Recipient required");
        }
    }

    public record InternalAnswerTurnStarted(
            String schemaVersion,
            UUID eventId,
            UUID battleId,
            long sequence,
            OffsetDateTime serverTime,
            UUID correlationId,
            List<UUID> participantAccountIds,
            int roundNumber,
            UUID answerTurnId,
            AnswerTurnStartedEvent.Seat speakerSeat,
            OffsetDateTime deadline,
            OffsetDateTime warningAt,
            String audioTrackId,
            String recordingReference,
            List<Double> vector,
            int strikeTotal,
            Map<String, String> privateIdentity,
            String reportNotes) {}
}
