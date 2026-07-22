package com.minduel.battle.api.ws.event;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class ParticipantMatchFoundProjectionMapper {
    public MatchFoundEvent map(InternalMatchFound source, Recipient recipient) {
        if (source == null || recipient == null || !source.recipientAccountId().equals(recipient.accountId())) {
            throw new SecurityException("Match event recipient is not authorised");
        }
        return new MatchFoundEvent(
                source.schemaVersion(),
                source.eventId(),
                MatchFoundEvent.Type.MATCH_FOUND,
                source.battleId(),
                source.sequence(),
                source.serverTime(),
                source.correlationId(),
                new MatchFoundEvent.Payload(
                        source.matchId(),
                        new MatchFoundEvent.SafeOpponent(
                                source.opponentParticipantId(), source.opponentAlias(), source.opponentAvatarId()),
                        source.leaseExpiresAt(),
                        source.mode(),
                        source.competitionVersionId()));
    }

    public record Recipient(UUID accountId) {
        public Recipient {
            if (accountId == null) throw new IllegalArgumentException("Recipient required");
        }
    }

    public record InternalMatchFound(
            String schemaVersion,
            UUID eventId,
            UUID battleId,
            long sequence,
            OffsetDateTime serverTime,
            UUID correlationId,
            UUID recipientAccountId,
            UUID matchId,
            UUID opponentParticipantId,
            String opponentAlias,
            String opponentAvatarId,
            OffsetDateTime leaseExpiresAt,
            MatchFoundEvent.Mode mode,
            UUID competitionVersionId,
            List<Double> vector,
            int strikeTotal,
            Map<String, String> privateIdentity,
            String reportNotes) {}
}
