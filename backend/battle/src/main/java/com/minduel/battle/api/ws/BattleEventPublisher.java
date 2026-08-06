package com.minduel.battle.api.ws;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

/** Allocates one authoritative sequence and publishes only recipient-safe projections. */
public final class BattleEventPublisher {
    private final BattleSequencePort sequences;
    private final RecipientDirectory recipients;
    private final ProjectionFactory projections;
    private final ReplayEventPort replay;
    private final ParticipantEventSink sink;

    public BattleEventPublisher(
            BattleSequencePort sequences,
            RecipientDirectory recipients,
            ProjectionFactory projections,
            ReplayEventPort replay,
            ParticipantEventSink sink) {
        this.sequences = java.util.Objects.requireNonNull(sequences);
        this.recipients = java.util.Objects.requireNonNull(recipients);
        this.projections = java.util.Objects.requireNonNull(projections);
        this.replay = java.util.Objects.requireNonNull(replay);
        this.sink = java.util.Objects.requireNonNull(sink);
    }

    public PublishedEvent publish(UUID battleId, Object domainEvent, UUID correlationId) {
        if (battleId == null || domainEvent == null || correlationId == null)
            throw new IllegalArgumentException("Battle, event and correlation identifiers required");
        long sequence = sequences.next(battleId);
        if (sequence < 0) throw new IllegalStateException("Sequence cannot be negative");
        OffsetDateTime serverTime = OffsetDateTime.now(ZoneOffset.UTC);
        List<Recipient> targets = List.copyOf(recipients.forBattle(battleId));
        if (targets.isEmpty()) throw new IllegalStateException("Battle has no recipients");
        for (Recipient target : targets) {
            RecipientProjection projection =
                    projections.project(domainEvent, target, battleId, sequence, serverTime, correlationId);
            if (!battleId.equals(projection.battleId())
                    || projection.sequence() != sequence
                    || !target.participantId().equals(projection.recipientParticipantId())) {
                throw new IllegalStateException("Projection identity or sequence mismatch");
            }
            replay.append(projection);
            sink.send(target, projection);
        }
        return new PublishedEvent(battleId, sequence, serverTime, targets.size());
    }

    public record Recipient(UUID accountId, UUID participantId, UUID sessionId) {}

    public record RecipientProjection(
            UUID battleId, long sequence, UUID recipientParticipantId, String schemaVersion, String json) {
        public RecipientProjection {
            if (battleId == null
                    || sequence < 0
                    || recipientParticipantId == null
                    || schemaVersion == null
                    || json == null) throw new IllegalArgumentException("Valid projection required");
        }
    }

    public record PublishedEvent(UUID battleId, long sequence, OffsetDateTime serverTime, int recipientCount) {}

    public interface BattleSequencePort {
        long next(UUID battleId);
    }

    public interface RecipientDirectory {
        List<Recipient> forBattle(UUID battleId);
    }

    public interface ProjectionFactory {
        RecipientProjection project(
                Object event,
                Recipient recipient,
                UUID battleId,
                long sequence,
                OffsetDateTime serverTime,
                UUID correlationId);
    }

    public interface ReplayEventPort {
        void append(RecipientProjection projection);
    }

    public interface ParticipantEventSink {
        void send(Recipient recipient, RecipientProjection projection);
    }
}
