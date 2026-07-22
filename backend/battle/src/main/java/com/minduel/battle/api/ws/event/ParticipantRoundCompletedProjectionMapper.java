package com.minduel.battle.api.ws.event;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class ParticipantRoundCompletedProjectionMapper {
    public RoundCompletedEvent map(InternalRoundCompleted source, Recipient recipient) {
        if (source == null
                || recipient == null
                || !source.participantAccountIds().contains(recipient.accountId())) {
            throw new SecurityException("Round completion recipient is not authorised");
        }
        return new RoundCompletedEvent(
                source.schemaVersion(),
                source.eventId(),
                RoundCompletedEvent.Type.ROUND_COMPLETED,
                source.battleId(),
                source.sequence(),
                source.serverTime(),
                source.correlationId(),
                new RoundCompletedEvent.Payload(source.roundNumber(), source.completedAt(), source.nextRoundNumber()));
    }

    public record Recipient(UUID accountId) {
        public Recipient {
            if (accountId == null) throw new IllegalArgumentException("Recipient required");
        }
    }

    public record InternalRoundCompleted(
            String schemaVersion,
            UUID eventId,
            UUID battleId,
            long sequence,
            OffsetDateTime serverTime,
            UUID correlationId,
            List<UUID> participantAccountIds,
            int roundNumber,
            OffsetDateTime completedAt,
            Integer nextRoundNumber,
            int seatAScore,
            int seatBScore,
            List<Double> vector,
            int strikeTotal,
            Map<String, String> privateIdentity,
            String reportNotes) {}
}
