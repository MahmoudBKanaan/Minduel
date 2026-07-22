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
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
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
    /** battleId → accountId → channels bound */
    private final Map<UUID, Map<UUID, Set<Channel>>> bindings = new ConcurrentHashMap<>();

    public ConnectBattleParticipantUseCase(BattleAggregatePort aggregates, Clock clock) {
        this.aggregates = Objects.requireNonNull(aggregates, "aggregates");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public record ConnectCommand(
            UUID battleId,
            Channel channel,
            UUID sessionId,
            UUID clientCommandId,
            long expectedSequence) {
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

        BattleAggregate aggregate = aggregates
                .findById(command.battleId())
                .orElseThrow(ObjectForbiddenException::new);

        BattleParticipant participant = aggregate.participants().stream()
                .filter(p -> p.accountId().equals(accountId))
                .findFirst()
                .orElseThrow(ObjectForbiddenException::new);
        ParticipantSeat seat = ParticipantSeat.parse(participant.seat());

        Map<UUID, Set<Channel>> battleBindings =
                bindings.computeIfAbsent(command.battleId(), k -> new ConcurrentHashMap<>());
        Set<Channel> actorChannels =
                battleBindings.computeIfAbsent(accountId, k -> ConcurrentHashMap.newKeySet());
        actorChannels.add(command.channel());

        if (command.channel() == Channel.CONTROL) {
            aggregate.connectControl(new ConnectControl(
                    accountId,
                    command.battleId(),
                    command.clientCommandId(),
                    command.expectedSequence(),
                    now));
        } else {
            // MEDIA requires control first for this actor
            if (!actorChannels.contains(Channel.CONTROL)) {
                throw new StateConflictException();
            }
            aggregate.connectMedia(new ConnectMedia(
                    accountId,
                    command.battleId(),
                    command.clientCommandId(),
                    command.expectedSequence(),
                    now));
        }

        aggregates.save(aggregate);
        List<BattleEvent> events = aggregate.pullEvents();

        boolean controlReady = actorChannels.contains(Channel.CONTROL);
        boolean mediaReady = actorChannels.contains(Channel.MEDIA);
        boolean bothFullyReady = bothParticipantsFullyReady(aggregate, battleBindings);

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

    private static boolean bothParticipantsFullyReady(
            BattleAggregate aggregate, Map<UUID, Set<Channel>> battleBindings) {
        for (BattleParticipant p : aggregate.participants()) {
            Set<Channel> channels = battleBindings.getOrDefault(p.accountId(), Set.of());
            if (!channels.contains(Channel.CONTROL) || !channels.contains(Channel.MEDIA)) {
                return false;
            }
        }
        return aggregate.participants().size() == 2;
    }

    /** Test/support: clear bindings for a battle. */
    void clearBindings(UUID battleId) {
        bindings.remove(battleId);
    }

    Optional<Set<Channel>> channelsFor(UUID battleId, UUID accountId) {
        Map<UUID, Set<Channel>> map = bindings.get(battleId);
        if (map == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(map.get(accountId)).map(Set::copyOf);
    }
}
