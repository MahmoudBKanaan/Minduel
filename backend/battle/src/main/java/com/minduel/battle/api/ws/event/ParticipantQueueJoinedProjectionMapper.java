package com.minduel.battle.api.ws.event;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class ParticipantQueueJoinedProjectionMapper {
    public QueueJoinedEvent map(InternalQueueJoined source, Recipient recipient) {
        if (source == null || recipient == null || !source.accountId().equals(recipient.accountId())) {
            throw new SecurityException("Queue event recipient is not authorised");
        }
        return new QueueJoinedEvent(
                source.schemaVersion(),
                source.eventId(),
                QueueJoinedEvent.Type.QUEUE_JOINED,
                source.battleId(),
                source.sequence(),
                source.serverTime(),
                source.correlationId(),
                new QueueJoinedEvent.Payload(
                        source.queueMembershipId(),
                        source.mode(),
                        source.partition(),
                        source.joinedAt(),
                        QueueJoinedEvent.Status.WAITING));
    }

    public record Recipient(UUID accountId) {
        public Recipient {
            if (accountId == null) throw new IllegalArgumentException("Recipient account required");
        }
    }

    public record InternalQueueJoined(
            String schemaVersion,
            UUID eventId,
            UUID battleId,
            long sequence,
            OffsetDateTime serverTime,
            UUID correlationId,
            UUID accountId,
            UUID queueMembershipId,
            QueueJoinedEvent.Mode mode,
            String partition,
            OffsetDateTime joinedAt,
            int rawQueueSize,
            List<Double> vector,
            int strikeTotal,
            Map<String, String> privateIdentity,
            String reportNotes) {}
}
