package com.minduel.battle.application;

import com.minduel.battle.application.port.BattleAggregatePort;
import com.minduel.battle.domain.BattleAggregate;
import com.minduel.battle.domain.BattleCommand.ConnectControl;
import com.minduel.battle.domain.BattleCommand.ConnectMedia;
import com.minduel.battle.domain.BattleEvent;
import com.minduel.battle.domain.BattleParticipant;
import com.minduel.battle.domain.BattleState;
import com.minduel.battle.domain.ParticipantSeat;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Binds authenticated control/media sessions to the correct battle seat (KB §14).
 *
 * <p>Each channel is bound independently. Aggregate transitions toward negotiation/preparing only
 * when both participants have the required channels ready (via {@link BattleAggregate#connectMedia}
 * / {@link BattleAggregate#connectControl}).
 */
@Service
public class ConnectBattleParticipantUseCase {
    public enum Channel {
        CONTROL,
        MEDIA
    }

    private final BattleAggregatePort aggregates;
    private final Clock clock;

    public ConnectBattleParticipantUseCase(BattleAggregatePort aggregates, Clock clock) {
        this.aggregates = Objects.requireNonNull(aggregates, "aggregates");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public record ConnectCommand(
            UUID battleId, Channel channel, UUID sessionId, UUID clientCommandId, long expectedSequence) {
        public ConnectCommand {
            Objects.requireNonNull(battleId, "battleId");
            Objects.requireNonNull(channel, "channel");
            Objects.requireNonNull(sessionId, "sessionId");
            Objects.requireNonNull(clientCommandId, "clientCommandId");
            if (expectedSequence < 0) {
                throw new IllegalArgumentException("expectedSequence must be non-negative");
            }
        }
    }

    public record ConnectResult(
            UUID battleId,
            ParticipantSeat seat,
            Channel channel,
            BattleState state,
            boolean controlReadyForActor,
            boolean mediaReadyForActor,
            boolean bothParticipantsFullyReady,
            List<BattleEvent> events) {
        public ConnectResult {
            events = List.copyOf(Objects.requireNonNull(events, "events"));
        }
    }

    public ConnectResult connect(ConnectCommand command, ActorContext actor) {
        if (command == null || actor == null || actor.correlationId() == null) {
            throw new IllegalArgumentException("Command and actor context are required");
        }
        if (actor.accountId().isEmpty()) {
            throw new AuthenticationFailureException();
        }
        UUID accountId = actor.accountId().orElseThrow();
        Instant now = clock.instant();

        BattleAggregate aggregate = aggregates.findById(command.battleId()).orElseThrow(ObjectForbiddenException::new);

        BattleParticipant participant = aggregate.participants().stream()
                .filter(p -> p.accountId().equals(accountId))
                .findFirst()
                .orElseThrow(ObjectForbiddenException::new);
        ParticipantSeat seat = ParticipantSeat.parse(participant.seat());

        if (command.channel() != Channel.CONTROL) {
            // A participant-authenticated control request is not evidence of LiveKit presence.
            throw new StateConflictException();
        }
        aggregate.connectControl(new ConnectControl(
                accountId, command.battleId(), command.clientCommandId(), command.expectedSequence(), now));

        aggregates.save(aggregate);
        List<BattleEvent> events = aggregate.pullEvents();

        boolean controlReady = aggregate.isControlReady(accountId);
        boolean mediaReady = aggregate.isMediaReady(accountId);
        boolean bothFullyReady = aggregate.bothParticipantsFullyReady();

        return new ConnectResult(
                command.battleId(),
                seat,
                command.channel(),
                aggregate.state(),
                controlReady,
                mediaReady,
                bothFullyReady,
                events);
    }

    /** Applies media readiness only after a signature-verified LiveKit server event. */
    public ConnectResult confirmMediaPresence(UUID battleId, UUID accountId, UUID liveKitEventId) {
        Objects.requireNonNull(battleId, "battleId");
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(liveKitEventId, "liveKitEventId");
        BattleAggregate aggregate = aggregates.findById(battleId).orElseThrow(ObjectForbiddenException::new);
        BattleParticipant participant = aggregate.participants().stream()
                .filter(candidate -> candidate.accountId().equals(accountId) && candidate.leftAt() == null)
                .findFirst()
                .orElseThrow(ObjectForbiddenException::new);
        if (!aggregate.isControlReady(accountId)) {
            throw new StateConflictException();
        }
        aggregate.connectMedia(
                new ConnectMedia(accountId, battleId, liveKitEventId, aggregate.sequence(), clock.instant()));
        aggregates.save(aggregate);
        List<BattleEvent> events = aggregate.pullEvents();
        return new ConnectResult(
                battleId,
                ParticipantSeat.parse(participant.seat()),
                Channel.MEDIA,
                aggregate.state(),
                true,
                aggregate.isMediaReady(accountId),
                aggregate.bothParticipantsFullyReady(),
                events);
    }

    /** Removes confirmed media presence when LiveKit reports that the participant left. */
    public void confirmMediaAbsence(UUID battleId, UUID accountId, UUID liveKitEventId) {
        Objects.requireNonNull(liveKitEventId, "liveKitEventId");
        BattleAggregate aggregate = aggregates.findById(battleId).orElseThrow(ObjectForbiddenException::new);
        aggregate.disconnectMedia(accountId, clock.instant(), liveKitEventId);
        aggregates.save(aggregate);
    }

    /** Clears all media presence when LiveKit confirms that the room finished. */
    public void confirmRoomFinished(UUID battleId, UUID liveKitEventId) {
        Objects.requireNonNull(liveKitEventId, "liveKitEventId");
        BattleAggregate aggregate = aggregates.findById(battleId).orElseThrow(ObjectForbiddenException::new);
        Instant now = clock.instant();
        for (BattleParticipant participant : aggregate.participants()) {
            aggregate.disconnectMedia(participant.accountId(), now, liveKitEventId);
        }
        aggregates.save(aggregate);
    }
}
