package com.minduel.battle.api.ws.event;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class ParticipantRoundDiscussionStartedProjectionMapper {
    public RoundDiscussionStartedEvent map(InternalRoundDiscussionStarted source, Recipient recipient) {
        if (source == null
                || recipient == null
                || !source.participantAccountIds().contains(recipient.accountId())) {
            throw new SecurityException("Round discussion recipient is not authorised");
        }
        return new RoundDiscussionStartedEvent(
                source.schemaVersion(),
                source.eventId(),
                RoundDiscussionStartedEvent.Type.ROUND_DISCUSSION_STARTED,
                source.battleId(),
                source.sequence(),
                source.serverTime(),
                source.correlationId(),
                new RoundDiscussionStartedEvent.Payload(
                        source.roundNumber(), source.startedAt(),
                        source.softDeadline(), source.maximumDeadline()));
    }

    public record Recipient(UUID accountId) {
        public Recipient {
            if (accountId == null) throw new IllegalArgumentException("Recipient required");
        }
    }

    public record InternalRoundDiscussionStarted(
            String schemaVersion,
            UUID eventId,
            UUID battleId,
            long sequence,
            OffsetDateTime serverTime,
            UUID correlationId,
            List<UUID> participantAccountIds,
            int roundNumber,
            OffsetDateTime startedAt,
            OffsetDateTime softDeadline,
            OffsetDateTime maximumDeadline,
            List<Double> vector,
            int strikeTotal,
            Map<String, String> privateIdentity,
            String reportNotes) {}
}
