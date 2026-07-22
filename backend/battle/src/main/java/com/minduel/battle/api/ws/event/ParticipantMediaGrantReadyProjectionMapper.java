package com.minduel.battle.api.ws.event;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class ParticipantMediaGrantReadyProjectionMapper {
    public MediaGrantReadyEvent map(InternalMediaGrantReady source, Recipient recipient) {
        if (source == null || recipient == null || !source.recipientAccountId().equals(recipient.accountId())) {
            throw new SecurityException("Media grant event recipient is not authorised");
        }
        return new MediaGrantReadyEvent(
                source.schemaVersion(),
                source.eventId(),
                MediaGrantReadyEvent.Type.MEDIA_GRANT_READY,
                source.battleId(),
                source.sequence(),
                source.serverTime(),
                source.correlationId(),
                new MediaGrantReadyEvent.Payload(source.battleId(), source.grantAvailable(), source.expiresAt()));
    }

    public record Recipient(UUID accountId) {
        public Recipient {
            if (accountId == null) throw new IllegalArgumentException("Recipient required");
        }
    }

    public record InternalMediaGrantReady(
            String schemaVersion,
            UUID eventId,
            UUID battleId,
            long sequence,
            OffsetDateTime serverTime,
            UUID correlationId,
            UUID recipientAccountId,
            boolean grantAvailable,
            OffsetDateTime expiresAt,
            String participantToken,
            String serverUrl,
            String roomName,
            String e2eeEnvelope,
            List<Double> vector,
            int strikeTotal,
            Map<String, String> privateIdentity,
            String reportNotes) {}
}
