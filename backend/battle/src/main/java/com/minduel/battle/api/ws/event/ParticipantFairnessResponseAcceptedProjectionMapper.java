package com.minduel.battle.api.ws.event;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class ParticipantFairnessResponseAcceptedProjectionMapper {
    public FairnessResponseAcceptedEvent map(InternalFairnessResponseAccepted source, Recipient recipient) {
        if (source == null || recipient == null || !source.respondingAccountId().equals(recipient.accountId())) {
            throw new SecurityException("Fairness acknowledgement recipient is not authorised");
        }
        return new FairnessResponseAcceptedEvent(
                source.schemaVersion(),
                source.eventId(),
                FairnessResponseAcceptedEvent.Type.FAIRNESS_RESPONSE_ACCEPTED,
                source.battleId(),
                source.sequence(),
                source.serverTime(),
                source.correlationId(),
                new FairnessResponseAcceptedEvent.Payload(
                        source.roundNumber(), source.response(), source.acceptedAt()));
    }

    public record Recipient(UUID accountId) {
        public Recipient {
            if (accountId == null) throw new IllegalArgumentException("Recipient required");
        }
    }

    public record InternalFairnessResponseAccepted(
            String schemaVersion,
            UUID eventId,
            UUID battleId,
            long sequence,
            OffsetDateTime serverTime,
            UUID correlationId,
            UUID respondingAccountId,
            int roundNumber,
            FairnessResponseAcceptedEvent.Response response,
            OffsetDateTime acceptedAt,
            boolean strikeCreated,
            int strikeTotal,
            List<Double> vector,
            Map<String, String> privateIdentity,
            String reportNotes) {}
}
