package com.minduel.battle.api.ws.event;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class ParticipantCompetitionOptionsProjectionMapper {
    public CompetitionOptionsEvent map(InternalCompetitionOptions source, Recipient recipient) {
        if (source == null || recipient == null || !source.recipientAccountId().equals(recipient.accountId())) {
            throw new SecurityException("Competition options recipient is not authorised");
        }
        List<CompetitionOptionsEvent.Option> options = source.options().stream()
                .map(option -> new CompetitionOptionsEvent.Option(
                        option.id(), option.title(), option.warnings(), option.difficulty(), option.activityBucket()))
                .toList();
        return new CompetitionOptionsEvent(
                source.schemaVersion(),
                source.eventId(),
                CompetitionOptionsEvent.Type.COMPETITION_OPTIONS,
                source.battleId(),
                source.sequence(),
                source.serverTime(),
                source.correlationId(),
                new CompetitionOptionsEvent.Payload(source.optionSetVersion(), options));
    }

    public record Recipient(UUID accountId) {
        public Recipient {
            if (accountId == null) throw new IllegalArgumentException("Recipient required");
        }
    }

    public record InternalOption(
            UUID id,
            String title,
            List<String> warnings,
            CompetitionOptionsEvent.Difficulty difficulty,
            CompetitionOptionsEvent.ActivityBucket activityBucket,
            double alignmentScore,
            List<Double> vector) {}

    public record InternalCompetitionOptions(
            String schemaVersion,
            UUID eventId,
            UUID battleId,
            long sequence,
            OffsetDateTime serverTime,
            UUID correlationId,
            UUID recipientAccountId,
            long optionSetVersion,
            List<InternalOption> options,
            int strikeTotal,
            Map<String, String> privateIdentity,
            String reportNotes) {}
}
