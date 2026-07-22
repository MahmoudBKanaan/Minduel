package com.minduel.battle.api.ws.event;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class ParticipantMatchReleasedProjectionMapper {
    public MatchReleasedEvent map(InternalMatchReleased source, Recipient recipient) {
        if (source == null || recipient == null || !source.recipientAccountId().equals(recipient.accountId())) {
            throw new SecurityException("Match release recipient is not authorised");
        }
        return new MatchReleasedEvent(
                source.schemaVersion(),
                source.eventId(),
                MatchReleasedEvent.Type.MATCH_RELEASED,
                source.battleId(),
                source.sequence(),
                source.serverTime(),
                source.correlationId(),
                new MatchReleasedEvent.Payload(source.matchId(), source.reason(), source.cooldownUntil()));
    }

    public record Recipient(UUID accountId) {
        public Recipient {
            if (accountId == null) throw new IllegalArgumentException("Recipient required");
        }
    }

    public record InternalMatchReleased(
            String schemaVersion,
            UUID eventId,
            UUID battleId,
            long sequence,
            OffsetDateTime serverTime,
            UUID correlationId,
            UUID recipientAccountId,
            UUID matchId,
            MatchReleasedEvent.Reason reason,
            OffsetDateTime cooldownUntil,
            List<Double> vector,
            int strikeTotal,
            Map<String, String> privateIdentity,
            String reportNotes) {}
}
