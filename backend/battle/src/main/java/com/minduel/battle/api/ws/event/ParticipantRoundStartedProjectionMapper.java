package com.minduel.battle.api.ws.event;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class ParticipantRoundStartedProjectionMapper {
    public RoundStartedEvent map(InternalRoundStarted source, Recipient recipient) {
        if (source == null
                || recipient == null
                || !source.participantAccountIds().contains(recipient.accountId())) {
            throw new SecurityException("Round event recipient is not authorised");
        }
        return new RoundStartedEvent(
                source.schemaVersion(),
                source.eventId(),
                RoundStartedEvent.Type.ROUND_STARTED,
                source.battleId(),
                source.sequence(),
                source.serverTime(),
                source.correlationId(),
                new RoundStartedEvent.Payload(
                        source.roundNumber(),
                        source.questionVersionId(),
                        source.wording(),
                        source.participantScoringGuidance(),
                        source.firstSpeakerSeat(),
                        source.deadline()));
    }

    public record Recipient(UUID accountId) {
        public Recipient {
            if (accountId == null) throw new IllegalArgumentException("Recipient required");
        }
    }

    public record InternalRoundStarted(
            String schemaVersion,
            UUID eventId,
            UUID battleId,
            long sequence,
            OffsetDateTime serverTime,
            UUID correlationId,
            List<UUID> participantAccountIds,
            int roundNumber,
            UUID questionVersionId,
            String wording,
            String participantScoringGuidance,
            RoundStartedEvent.Seat firstSpeakerSeat,
            OffsetDateTime deadline,
            String hiddenRubric,
            String answerKey,
            List<Double> vector,
            int strikeTotal,
            Map<String, String> privateIdentity,
            String reportNotes) {}
}
