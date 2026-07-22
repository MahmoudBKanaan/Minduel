package com.minduel.battle.api.ws.event;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class ParticipantExperienceUpdatedProjectionMapper {
    public ExperienceUpdatedEvent map(InternalExperienceUpdate source, Recipient recipient) {
        if (source == null
                || recipient == null
                || !source.participantAccountIds().contains(recipient.accountId()))
            throw new SecurityException("Experience update recipient is not authorised");
        ParticipantUpdate update = source.updates().get(recipient.accountId());
        if (update == null) throw new SecurityException("Participant-specific experience update is unavailable");
        return new ExperienceUpdatedEvent(
                source.schemaVersion(),
                source.eventId(),
                ExperienceUpdatedEvent.Type.EXPERIENCE_UPDATED,
                source.battleId(),
                source.sequence(),
                source.serverTime(),
                source.correlationId(),
                new ExperienceUpdatedEvent.Payload(
                        update.previousTotal(),
                        update.gain(),
                        update.newTotal(),
                        update.titleKey(),
                        source.progressionVersion()));
    }

    public record Recipient(UUID accountId) {
        public Recipient {
            if (accountId == null) throw new IllegalArgumentException("Recipient required");
        }
    }

    public record ParticipantUpdate(long previousTotal, long gain, long newTotal, String titleKey) {}

    public record InternalExperienceUpdate(
            String schemaVersion,
            UUID eventId,
            UUID battleId,
            long sequence,
            OffsetDateTime serverTime,
            UUID correlationId,
            List<UUID> participantAccountIds,
            Map<UUID, ParticipantUpdate> updates,
            String progressionVersion,
            List<Double> vector,
            int strikeTotal,
            Map<String, String> privateIdentity,
            String reportNotes,
            Map<UUID, Long> otherParticipantTotals) {}
}
