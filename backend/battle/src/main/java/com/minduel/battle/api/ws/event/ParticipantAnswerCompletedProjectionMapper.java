package com.minduel.battle.api.ws.event;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class ParticipantAnswerCompletedProjectionMapper {
    public AnswerCompletedEvent map(InternalAnswerCompleted source, Recipient recipient) {
        if (source == null
                || recipient == null
                || !source.participantAccountIds().contains(recipient.accountId())) {
            throw new SecurityException("Answer completion recipient is not authorised");
        }
        return new AnswerCompletedEvent(
                source.schemaVersion(),
                source.eventId(),
                AnswerCompletedEvent.Type.ANSWER_COMPLETED,
                source.battleId(),
                source.sequence(),
                source.serverTime(),
                source.correlationId(),
                new AnswerCompletedEvent.Payload(source.roundNumber(), source.answerTurnId(), source.speakerSeat()));
    }

    public record Recipient(UUID accountId) {
        public Recipient {
            if (accountId == null) throw new IllegalArgumentException("Recipient required");
        }
    }

    public record InternalAnswerCompleted(
            String schemaVersion,
            UUID eventId,
            UUID battleId,
            long sequence,
            OffsetDateTime serverTime,
            UUID correlationId,
            List<UUID> participantAccountIds,
            int roundNumber,
            UUID answerTurnId,
            AnswerCompletedEvent.Seat speakerSeat,
            String audioReference,
            String transcript,
            Integer score,
            List<Double> vector,
            int strikeTotal,
            Map<String, String> privateIdentity,
            String reportNotes) {}
}
