package com.minduel.battle.api.ws.event;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class ParticipantPeerScoreAcceptedProjectionMapper {
    public PeerScoreAcceptedEvent map(InternalPeerScoreAccepted source, Recipient recipient) {
        if (source == null
                || recipient == null
                || !source.participantAccountIds().contains(recipient.accountId())) {
            throw new SecurityException("Peer-score acknowledgement recipient is not authorised");
        }
        Integer ownScore = source.scorerAccountId().equals(recipient.accountId()) ? source.score() : null;
        return new PeerScoreAcceptedEvent(
                source.schemaVersion(),
                source.eventId(),
                PeerScoreAcceptedEvent.Type.PEER_SCORE_ACCEPTED,
                source.battleId(),
                source.sequence(),
                source.serverTime(),
                source.correlationId(),
                new PeerScoreAcceptedEvent.Payload(
                        source.roundNumber(), source.submittedScoreId(), source.acceptedAt(), ownScore));
    }

    public record Recipient(UUID accountId) {
        public Recipient {
            if (accountId == null) throw new IllegalArgumentException("Recipient required");
        }
    }

    public record InternalPeerScoreAccepted(
            String schemaVersion,
            UUID eventId,
            UUID battleId,
            long sequence,
            OffsetDateTime serverTime,
            UUID correlationId,
            List<UUID> participantAccountIds,
            UUID scorerAccountId,
            int roundNumber,
            UUID submittedScoreId,
            OffsetDateTime acceptedAt,
            int score,
            UUID scoredParticipantId,
            List<Double> vector,
            int strikeTotal,
            Map<String, String> privateIdentity,
            String reportNotes) {}
}
