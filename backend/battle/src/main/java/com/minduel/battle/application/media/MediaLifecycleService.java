package com.minduel.battle.application.media;

import com.minduel.battle.application.media.MediaGrantPort.CloseRoomCommand;
import com.minduel.battle.application.media.MediaGrantPort.CreateRoomCommand;
import com.minduel.battle.application.media.MediaGrantPort.MediaRoom;
import com.minduel.battle.application.media.MediaGrantPort.RevokeParticipantCommand;
import com.minduel.battle.application.port.BattleAggregatePort;
import com.minduel.battle.domain.BattleAggregate;
import com.minduel.battle.domain.BattleParticipant;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Service;

/**
 * Battle media lifecycle (KB §24.5).
 *
 * <ol>
 *   <li>Create room after both participants have accepted the match
 *   <li>Wait until both control and media paths are ready before treating the battle as media-ready
 *   <li>Close the room at termination and destroy E2EE keys
 * </ol>
 */
@Service
public final class MediaLifecycleService {
    public enum ReadyChannel {
        CONTROL,
        MEDIA
    }

    public enum LifecyclePhase {
        AWAITING_ACCEPTANCE,
        ROOM_CREATED,
        AWAITING_READY,
        MEDIA_READY,
        TERMINATED
    }

    private final MediaGrantPort mediaGrants;
    private final E2eeKeyEnvelopeService e2eeKeys;
    private final IssueMediaGrantUseCase grantUseCase;
    private final MediaBindingStore bindings;
    private final BattleAggregatePort aggregates;
    private final Clock clock;

    private final Map<UUID, LifecycleState> states = new ConcurrentHashMap<>();

    @org.springframework.beans.factory.annotation.Autowired
    public MediaLifecycleService(
            MediaGrantPort mediaGrants,
            E2eeKeyEnvelopeService e2eeKeys,
            IssueMediaGrantUseCase grantUseCase,
            BattleAggregatePort aggregates,
            MediaBindingStore bindings,
            Clock clock) {
        this.mediaGrants = Objects.requireNonNull(mediaGrants, "mediaGrants");
        this.e2eeKeys = Objects.requireNonNull(e2eeKeys, "e2eeKeys");
        this.grantUseCase = Objects.requireNonNull(grantUseCase, "grantUseCase");
        this.bindings = Objects.requireNonNull(bindings, "bindings");
        this.aggregates = Objects.requireNonNull(aggregates, "aggregates");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public MediaLifecycleService(
            MediaGrantPort mediaGrants,
            E2eeKeyEnvelopeService e2eeKeys,
            IssueMediaGrantUseCase grantUseCase,
            BattleAggregatePort aggregates,
            Clock clock) {
        this(mediaGrants, e2eeKeys, grantUseCase, aggregates, grantUseCase.bindingStore(), clock);
    }

    /**
     * Called when both participants have accepted the match. Creates the LiveKit room for the
     * battle (idempotent).
     */
    public MediaRoom onBothParticipantsAccepted(UUID battleId) {
        Objects.requireNonNull(battleId, "battleId");
        String roomName = bindings.roomForBattle(battleId).roomName();
        MediaRoom room = mediaGrants.createRoom(new CreateRoomCommand(battleId, roomName));
        states.compute(battleId, (id, existing) -> {
            LifecycleState next = existing == null ? LifecycleState.initial(id, roomName) : existing;
            return next.withPhase(LifecyclePhase.ROOM_CREATED).withRoomCreatedAt(clock.instant());
        });
        return room;
    }

    /**
     * Records control or media readiness for one participant. When both seats report both channels,
     * the battle is media-ready.
     */
    public LifecycleSnapshot markReady(UUID battleId, UUID accountId, ReadyChannel channel) {
        Objects.requireNonNull(battleId, "battleId");
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(channel, "channel");

        BattleAggregate battle =
                aggregates.findById(battleId).orElseThrow(() -> new IllegalArgumentException("battle not found"));
        BattleParticipant participant = battle.participants().stream()
                .filter(p -> p.accountId().equals(accountId))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("not a participant"));

        LifecycleState updated = states.compute(battleId, (id, existing) -> {
            LifecycleState state = existing == null
                    ? LifecycleState.initial(id, bindings.roomForBattle(id).roomName())
                    : existing;
            if (state.phase() == LifecyclePhase.TERMINATED) {
                return state;
            }
            if (state.phase() == LifecyclePhase.AWAITING_ACCEPTANCE) {
                // Room should already exist after accept; create defensively
                mediaGrants.createRoom(new CreateRoomCommand(battleId, state.roomName()));
                state = state.withPhase(LifecyclePhase.ROOM_CREATED).withRoomCreatedAt(clock.instant());
            }
            LifecycleState withReady = state.withReady(participant.seat(), channel);
            if (withReady.bothSeatsFullyReady(battle.participants())) {
                return withReady.withPhase(LifecyclePhase.MEDIA_READY).withMediaReadyAt(clock.instant());
            }
            return withReady.withPhase(LifecyclePhase.AWAITING_READY);
        });
        return updated.snapshot();
    }

    public boolean isMediaReady(UUID battleId) {
        LifecycleState state = states.get(battleId);
        return state != null && state.phase() == LifecyclePhase.MEDIA_READY;
    }

    public Optional<LifecycleSnapshot> snapshot(UUID battleId) {
        LifecycleState state = states.get(battleId);
        return state == null ? Optional.empty() : Optional.of(state.snapshot());
    }

    /**
     * Terminates media for a battle: revokes grants, closes room, destroys E2EE keys.
     */
    public void onBattleTerminated(UUID battleId, MediaGrantPolicy.RevocationReason reason) {
        Objects.requireNonNull(battleId, "battleId");
        Objects.requireNonNull(reason, "reason");
        String roomName = bindings.roomForBattle(battleId).roomName();

        aggregates.findById(battleId).ifPresent(battle -> {
            for (BattleParticipant participant : battle.participants()) {
                if (!grantUseCase.revokeActiveGrant(battleId, participant.accountId(), reason)) {
                    bindings.findParticipant(battleId, participant.accountId()).ifPresent(binding -> {
                        mediaGrants.revokeParticipant(
                                new RevokeParticipantCommand(battleId, roomName, binding.participantIdentity()));
                        bindings.markParticipantRevoked(battleId, participant.accountId(), clock.instant());
                    });
                }
            }
        });

        mediaGrants.closeRoom(new CloseRoomCommand(battleId, roomName));
        bindings.markRoomClosed(battleId, clock.instant());
        e2eeKeys.destroyBattleKey(battleId);
        grantUseCase.revokeAllForBattle(battleId, reason);

        states.compute(battleId, (id, existing) -> {
            LifecycleState state = existing == null ? LifecycleState.initial(id, roomName) : existing;
            return state.withPhase(LifecyclePhase.TERMINATED).withTerminatedAt(clock.instant());
        });
    }

    /** Leave / ban / deletion path for a single participant. */
    public void onParticipantRemoved(UUID battleId, UUID accountId, MediaGrantPolicy.RevocationReason reason) {
        Objects.requireNonNull(battleId, "battleId");
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(reason, "reason");
        if (!grantUseCase.revokeActiveGrant(battleId, accountId, reason)) {
            bindings.findRoom(battleId).ifPresent(room -> bindings.findParticipant(battleId, accountId)
                    .ifPresent(participant -> {
                        mediaGrants.revokeParticipant(new RevokeParticipantCommand(
                                battleId, room.roomName(), participant.participantIdentity()));
                        bindings.markParticipantRevoked(battleId, accountId, clock.instant());
                    }));
        }
    }

    public record LifecycleSnapshot(
            UUID battleId,
            String roomName,
            LifecyclePhase phase,
            Instant roomCreatedAt,
            Instant mediaReadyAt,
            Instant terminatedAt,
            Set<String> readyControlSeats,
            Set<String> readyMediaSeats) {
        public LifecycleSnapshot {
            readyControlSeats = Set.copyOf(readyControlSeats);
            readyMediaSeats = Set.copyOf(readyMediaSeats);
        }
    }

    private static final class LifecycleState {
        private final UUID battleId;
        private final String roomName;
        private final LifecyclePhase phase;
        private final Instant roomCreatedAt;
        private final Instant mediaReadyAt;
        private final Instant terminatedAt;
        private final Set<String> readyControlSeats;
        private final Set<String> readyMediaSeats;

        private LifecycleState(
                UUID battleId,
                String roomName,
                LifecyclePhase phase,
                Instant roomCreatedAt,
                Instant mediaReadyAt,
                Instant terminatedAt,
                Set<String> readyControlSeats,
                Set<String> readyMediaSeats) {
            this.battleId = battleId;
            this.roomName = roomName;
            this.phase = phase;
            this.roomCreatedAt = roomCreatedAt;
            this.mediaReadyAt = mediaReadyAt;
            this.terminatedAt = terminatedAt;
            this.readyControlSeats = readyControlSeats;
            this.readyMediaSeats = readyMediaSeats;
        }

        static LifecycleState initial(UUID battleId, String roomName) {
            return new LifecycleState(
                    battleId,
                    roomName,
                    LifecyclePhase.AWAITING_ACCEPTANCE,
                    null,
                    null,
                    null,
                    ConcurrentHashMap.newKeySet(),
                    ConcurrentHashMap.newKeySet());
        }

        LifecyclePhase phase() {
            return phase;
        }

        String roomName() {
            return roomName;
        }

        LifecycleState withPhase(LifecyclePhase next) {
            return new LifecycleState(
                    battleId,
                    roomName,
                    next,
                    roomCreatedAt,
                    mediaReadyAt,
                    terminatedAt,
                    readyControlSeats,
                    readyMediaSeats);
        }

        LifecycleState withRoomCreatedAt(Instant at) {
            return new LifecycleState(
                    battleId, roomName, phase, at, mediaReadyAt, terminatedAt, readyControlSeats, readyMediaSeats);
        }

        LifecycleState withMediaReadyAt(Instant at) {
            return new LifecycleState(
                    battleId, roomName, phase, roomCreatedAt, at, terminatedAt, readyControlSeats, readyMediaSeats);
        }

        LifecycleState withTerminatedAt(Instant at) {
            return new LifecycleState(
                    battleId, roomName, phase, roomCreatedAt, mediaReadyAt, at, readyControlSeats, readyMediaSeats);
        }

        LifecycleState withReady(String seat, ReadyChannel channel) {
            Set<String> control = ConcurrentHashMap.newKeySet();
            control.addAll(readyControlSeats);
            Set<String> media = ConcurrentHashMap.newKeySet();
            media.addAll(readyMediaSeats);
            if (channel == ReadyChannel.CONTROL) {
                control.add(seat);
            } else {
                media.add(seat);
            }
            return new LifecycleState(
                    battleId, roomName, phase, roomCreatedAt, mediaReadyAt, terminatedAt, control, media);
        }

        boolean bothSeatsFullyReady(java.util.List<BattleParticipant> participants) {
            Set<String> required =
                    participants.stream().map(BattleParticipant::seat).collect(java.util.stream.Collectors.toSet());
            return required.size() == 2
                    && readyControlSeats.containsAll(required)
                    && readyMediaSeats.containsAll(required);
        }

        LifecycleSnapshot snapshot() {
            return new LifecycleSnapshot(
                    battleId,
                    roomName,
                    phase,
                    roomCreatedAt,
                    mediaReadyAt,
                    terminatedAt,
                    Set.copyOf(readyControlSeats),
                    Set.copyOf(readyMediaSeats));
        }
    }
}
