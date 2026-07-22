package com.minduel.battle.api.ws.event;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class ParticipantScoresRevealedProjectionMapper {
    public ScoresRevealedEvent map(InternalScoresRevealed source, Recipient recipient) {
        if (source == null || recipient == null) {
            throw new SecurityException("Score reveal recipient is not authorised");
        }
        ReceivedScore received = source.receivedScoresByAccount().get(recipient.accountId());
        if (received == null || source.receivedScoresByAccount().size() != 2) {
            throw new SecurityException("Participant-specific score projection unavailable");
        }
        return new ScoresRevealedEvent(
                source.schemaVersion(),
                source.eventId(),
                ScoresRevealedEvent.Type.SCORES_REVEALED,
                source.battleId(),
                source.sequence(),
                source.serverTime(),
                source.correlationId(),
                new ScoresRevealedEvent.Payload(
                        source.roundNumber(),
                        received.receivedScoreId(),
                        received.receivedScore(),
                        ScoresRevealedEvent.OpponentReceivedState.REVEALED));
    }

    public record Recipient(UUID accountId) {
        public Recipient {
            if (accountId == null) throw new IllegalArgumentException("Recipient required");
        }
    }

    public record ReceivedScore(UUID receivedScoreId, int receivedScore, UUID scorerAccountId) {}

    public record InternalScoresRevealed(
            String schemaVersion,
            UUID eventId,
            UUID battleId,
            long sequence,
            OffsetDateTime serverTime,
            UUID correlationId,
            int roundNumber,
            Map<UUID, ReceivedScore> receivedScoresByAccount,
            List<Double> vector,
            int strikeTotal,
            Map<String, String> privateIdentity,
            String reportNotes) {}
}
