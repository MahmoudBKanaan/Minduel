package com.minduel.battle.api.ws.event;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class ParticipantStateSnapshotProjectionMapper {
    public StateSnapshotEvent map(InternalSnapshot source, Recipient recipient) {
        if (source == null
                || recipient == null
                || !source.participantAccountIds().contains(recipient.accountId())) {
            throw new SecurityException("Snapshot recipient is not authorised");
        }
        ParticipantView view = source.views().get(recipient.accountId());
        if (view == null) throw new SecurityException("Participant-specific snapshot is unavailable");
        return new StateSnapshotEvent(
                source.schemaVersion(),
                source.eventId(),
                StateSnapshotEvent.Type.STATE_SNAPSHOT,
                source.battleId(),
                source.sequence(),
                source.serverTime(),
                source.correlationId(),
                new StateSnapshotEvent.Payload(
                        new StateSnapshotEvent.Battle(source.battleId(), view.participant(), view.opponent()),
                        source.sequence(),
                        source.state(),
                        source.round(),
                        source.deadlines(),
                        view.scores()));
    }

    public record Recipient(UUID accountId) {
        public Recipient {
            if (accountId == null) throw new IllegalArgumentException("Recipient required");
        }
    }

    public record ParticipantView(
            StateSnapshotEvent.Participant participant,
            StateSnapshotEvent.Opponent opponent,
            StateSnapshotEvent.ParticipantScores scores) {}

    public record InternalSnapshot(
            String schemaVersion,
            UUID eventId,
            UUID battleId,
            long sequence,
            OffsetDateTime serverTime,
            UUID correlationId,
            List<UUID> participantAccountIds,
            StateSnapshotEvent.State state,
            StateSnapshotEvent.Round round,
            StateSnapshotEvent.Deadlines deadlines,
            Map<UUID, ParticipantView> views,
            List<Double> vector,
            int strikeTotal,
            Map<String, String> privateIdentity,
            String reportNotes,
            Integer opponentSubmittedScore) {}
}
