package com.minduel.battle.api.ws.event;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class ParticipantBattleTerminatedProjectionMapper {
    public BattleTerminatedEvent map(InternalTermination source, Recipient recipient) {
        if (source == null
                || recipient == null
                || !source.participantAccountIds().contains(recipient.accountId()))
            throw new SecurityException("Battle termination recipient is not authorised");
        ParticipantTermination view = source.participantViews().get(recipient.accountId());
        if (view == null) throw new SecurityException("Participant-specific termination is unavailable");
        return new BattleTerminatedEvent(
                source.schemaVersion(),
                source.eventId(),
                BattleTerminatedEvent.Type.BATTLE_TERMINATED,
                source.battleId(),
                source.sequence(),
                source.serverTime(),
                source.correlationId(),
                new BattleTerminatedEvent.Payload(
                        source.reason(),
                        source.terminatedAt(),
                        view.resultStatus(),
                        view.reportAllowed(),
                        view.experienceAwarded()));
    }

    public record Recipient(UUID accountId) {
        public Recipient {
            if (accountId == null) throw new IllegalArgumentException("Recipient required");
        }
    }

    public record ParticipantTermination(
            BattleTerminatedEvent.ResultStatus resultStatus, boolean reportAllowed, boolean experienceAwarded) {}

    public record InternalTermination(
            String schemaVersion,
            UUID eventId,
            UUID battleId,
            long sequence,
            OffsetDateTime serverTime,
            UUID correlationId,
            List<UUID> participantAccountIds,
            BattleTerminatedEvent.Reason reason,
            OffsetDateTime terminatedAt,
            Map<UUID, ParticipantTermination> participantViews,
            List<Double> vector,
            int strikeTotal,
            Map<String, String> privateIdentity,
            String reportNotes,
            String moderationReason,
            UUID reporterAccountId) {}
}
