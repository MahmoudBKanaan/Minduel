package com.minduel.battle.api.ws.event;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class ParticipantBothScoresLockedProjectionMapper {
    public BothScoresLockedEvent map(InternalBothScoresLocked source, Recipient recipient) {
        if (source == null
                || recipient == null
                || !source.participantAccountIds().contains(recipient.accountId())) {
            throw new SecurityException("Score-lock recipient is not authorised");
        }
        return new BothScoresLockedEvent(
                source.schemaVersion(),
                source.eventId(),
                BothScoresLockedEvent.Type.BOTH_SCORES_LOCKED,
                source.battleId(),
                source.sequence(),
                source.serverTime(),
                source.correlationId(),
                new BothScoresLockedEvent.Payload(source.roundNumber(), source.lockedAt()));
    }

    public record Recipient(UUID accountId) {
        public Recipient {
            if (accountId == null) throw new IllegalArgumentException("Recipient required");
        }
    }

    public record InternalBothScoresLocked(
            String schemaVersion,
            UUID eventId,
            UUID battleId,
            long sequence,
            OffsetDateTime serverTime,
            UUID correlationId,
            List<UUID> participantAccountIds,
            int roundNumber,
            OffsetDateTime lockedAt,
            int seatAScore,
            int seatBScore,
            List<Double> vector,
            int strikeTotal,
            Map<String, String> privateIdentity,
            String reportNotes) {}
}
