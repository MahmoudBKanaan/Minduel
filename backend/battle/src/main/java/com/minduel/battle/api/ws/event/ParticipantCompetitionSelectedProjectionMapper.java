package com.minduel.battle.api.ws.event;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class ParticipantCompetitionSelectedProjectionMapper {
    public CompetitionSelectedEvent map(InternalCompetitionSelected source, Recipient recipient) {
        if (source == null || recipient == null || !source.recipientAccountId().equals(recipient.accountId())) {
            throw new SecurityException("Competition selection recipient is not authorised");
        }
        return new CompetitionSelectedEvent(
                source.schemaVersion(),
                source.eventId(),
                CompetitionSelectedEvent.Type.COMPETITION_SELECTED,
                source.battleId(),
                source.sequence(),
                source.serverTime(),
                source.correlationId(),
                new CompetitionSelectedEvent.Payload(
                        source.competitionVersionId(), source.title(), source.selectionReason()));
    }

    public record Recipient(UUID accountId) {
        public Recipient {
            if (accountId == null) throw new IllegalArgumentException("Recipient required");
        }
    }

    public record InternalCompetitionSelected(
            String schemaVersion,
            UUID eventId,
            UUID battleId,
            long sequence,
            OffsetDateTime serverTime,
            UUID correlationId,
            UUID recipientAccountId,
            UUID competitionVersionId,
            String title,
            CompetitionSelectedEvent.SelectionReason selectionReason,
            String matchingRationale,
            List<Double> vector,
            int strikeTotal,
            Map<String, String> privateIdentity,
            String reportNotes) {}
}
