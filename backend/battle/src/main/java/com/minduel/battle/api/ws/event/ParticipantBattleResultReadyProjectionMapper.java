package com.minduel.battle.api.ws.event;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class ParticipantBattleResultReadyProjectionMapper {
    public BattleResultReadyEvent map(InternalResult source, Recipient recipient) {
        if (source == null
                || recipient == null
                || !source.participantAccountIds().contains(recipient.accountId()))
            throw new SecurityException("Battle result recipient is not authorised");
        ParticipantResult result = source.results().get(recipient.accountId());
        if (result == null) throw new SecurityException("Participant-specific result is unavailable");
        return new BattleResultReadyEvent(
                source.schemaVersion(),
                source.eventId(),
                BattleResultReadyEvent.Type.BATTLE_RESULT_READY,
                source.battleId(),
                source.sequence(),
                source.serverTime(),
                source.correlationId(),
                new BattleResultReadyEvent.Payload(
                        result.outcome(),
                        result.aliases(),
                        result.rawScores(),
                        result.strikeTotals(),
                        result.penalties(),
                        result.adjustedScores(),
                        result.experienceAward(),
                        result.title()));
    }

    public record Recipient(UUID accountId) {
        public Recipient {
            if (accountId == null) throw new IllegalArgumentException("Recipient required");
        }
    }

    public record ParticipantResult(
            BattleResultReadyEvent.Outcome outcome,
            BattleResultReadyEvent.Aliases aliases,
            BattleResultReadyEvent.Scores rawScores,
            BattleResultReadyEvent.StrikeTotals strikeTotals,
            BattleResultReadyEvent.Penalties penalties,
            BattleResultReadyEvent.Scores adjustedScores,
            int experienceAward,
            String title) {}

    public record InternalResult(
            String schemaVersion,
            UUID eventId,
            UUID battleId,
            long sequence,
            OffsetDateTime serverTime,
            UUID correlationId,
            List<UUID> participantAccountIds,
            Map<UUID, ParticipantResult> results,
            List<Double> vector,
            int strikeTotal,
            Map<String, String> privateIdentity,
            String reportNotes,
            Map<String, Object> moderationData) {}
}
