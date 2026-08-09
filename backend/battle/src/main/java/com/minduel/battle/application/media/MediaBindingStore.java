package com.minduel.battle.application.media;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Durable opaque binding between application battle identities and LiveKit identifiers. */
public interface MediaBindingStore {
    RoomBinding roomForBattle(UUID battleId);

    ParticipantBinding participantForBattle(UUID battleId, UUID accountId, String seat);

    Optional<RoomBinding> findRoom(UUID battleId);

    default Optional<RoomBinding> findRoomByName(String roomName) {
        return Optional.empty();
    }

    Optional<ParticipantBinding> findParticipant(UUID battleId, UUID accountId);

    default Optional<ParticipantBinding> findParticipantByIdentity(String participantIdentity) {
        return Optional.empty();
    }

    List<RoomBinding> findRoomsForActiveBattles();

    void markParticipantRevoked(UUID battleId, UUID accountId, Instant revokedAt);

    default void markParticipantAuthorized(UUID battleId, UUID accountId) {}

    void markRoomClosed(UUID battleId, Instant closedAt);

    record RoomBinding(UUID battleId, String roomName, Instant createdAt) {}

    record ParticipantBinding(
            UUID battleId, UUID accountId, String seat, String participantIdentity, Instant createdAt) {}

    static MediaBindingStore inMemory() {
        return new MediaBindingStore() {
            private final Map<UUID, RoomBinding> rooms = new ConcurrentHashMap<>();
            private final Map<String, ParticipantBinding> participants = new ConcurrentHashMap<>();

            @Override
            public RoomBinding roomForBattle(UUID battleId) {
                return rooms.computeIfAbsent(battleId, id -> new RoomBinding(id, opaque("mr_"), Instant.now()));
            }

            @Override
            public ParticipantBinding participantForBattle(UUID battleId, UUID accountId, String seat) {
                roomForBattle(battleId);
                return participants.computeIfAbsent(
                        battleId + ":" + accountId,
                        ignored -> new ParticipantBinding(battleId, accountId, seat, opaque("mp_"), Instant.now()));
            }

            @Override
            public Optional<RoomBinding> findRoom(UUID battleId) {
                return Optional.ofNullable(rooms.get(battleId));
            }

            @Override
            public Optional<RoomBinding> findRoomByName(String roomName) {
                return rooms.values().stream()
                        .filter(binding -> binding.roomName().equals(roomName))
                        .findFirst();
            }

            @Override
            public Optional<ParticipantBinding> findParticipant(UUID battleId, UUID accountId) {
                return Optional.ofNullable(participants.get(battleId + ":" + accountId));
            }

            @Override
            public Optional<ParticipantBinding> findParticipantByIdentity(String participantIdentity) {
                return participants.values().stream()
                        .filter(binding -> binding.participantIdentity().equals(participantIdentity))
                        .findFirst();
            }

            @Override
            public List<RoomBinding> findRoomsForActiveBattles() {
                return List.copyOf(rooms.values());
            }

            @Override
            public void markParticipantRevoked(UUID battleId, UUID accountId, Instant revokedAt) {}

            @Override
            public void markParticipantAuthorized(UUID battleId, UUID accountId) {}

            @Override
            public void markRoomClosed(UUID battleId, Instant closedAt) {
                rooms.remove(battleId);
            }
        };
    }

    private static String opaque(String prefix) {
        return prefix + UUID.randomUUID().toString().replace("-", "");
    }
}
