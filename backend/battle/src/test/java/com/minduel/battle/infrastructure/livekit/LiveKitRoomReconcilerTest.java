package com.minduel.battle.infrastructure.livekit;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.minduel.battle.application.media.LiveKitCredentialSource;
import com.minduel.battle.application.media.LiveKitCredentialSource.LiveKitCredentials;
import com.minduel.battle.application.media.MediaBindingStore;
import com.minduel.battle.application.media.MediaGrantPort;
import java.net.URI;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

final class LiveKitRoomReconcilerTest {
    @Test
    void recreatesMissingEligibleRoomAndDeletesOrphanedManagedRoom() {
        UUID activeBattle = UUID.randomUUID();
        MediaBindingStore.RoomBinding active =
                new MediaBindingStore.RoomBinding(activeBattle, "mr_aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa", Instant.EPOCH);
        MediaBindingStore bindings = new StubBindings(List.of(active));
        RecordingRooms rooms = new RecordingRooms(List.of(new LiveKitRoomServiceGateway.RemoteRoom(
                "mr_bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb", "{\"battleId\":\"" + UUID.randomUUID() + "\"}")));
        LiveKitRoomReconciler reconciler =
                new LiveKitRoomReconciler(bindings, rooms, credentials(), new ObjectMapper());

        LiveKitRoomReconciler.ReconciliationReport report = reconciler.reconcile();

        assertEquals(1, report.eligibleBindings());
        assertEquals(List.of(active.roomName()), rooms.created);
        assertEquals(List.of("mr_bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb"), rooms.deleted);
    }

    @Test
    void leavesMatchingRoomAndUnmanagedRoomsUntouched() {
        UUID battleId = UUID.randomUUID();
        String roomName = "mr_cccccccccccccccccccccccccccccccc";
        MediaBindingStore.RoomBinding active = new MediaBindingStore.RoomBinding(battleId, roomName, Instant.EPOCH);
        RecordingRooms rooms = new RecordingRooms(List.of(
                new LiveKitRoomServiceGateway.RemoteRoom(roomName, "{\"battleId\":\"" + battleId + "\"}"),
                new LiveKitRoomServiceGateway.RemoteRoom("unmanaged-room", "")));

        LiveKitRoomReconciler.ReconciliationReport report = new LiveKitRoomReconciler(
                        new StubBindings(List.of(active)), rooms, credentials(), new ObjectMapper())
                .reconcile();

        assertEquals(0, report.createdRooms());
        assertEquals(0, report.deletedRooms());
    }

    private static LiveKitCredentialSource credentials() {
        return () -> new LiveKitCredentials(
                "api-key-test",
                "api-secret-test-value-at-least-32-chars",
                URI.create("http://livekit:7880"),
                URI.create("wss://livekit.minduel.local"),
                List.of(new MediaGrantPort.IceServer(
                        List.of(URI.create("turn:turn.minduel.local:3478")), "turn-user", "turn-password")));
    }

    private static final class RecordingRooms implements LiveKitRoomServiceGateway {
        private final List<RemoteRoom> remote;
        private final List<String> created = new ArrayList<>();
        private final List<String> deleted = new ArrayList<>();

        private RecordingRooms(List<RemoteRoom> remote) {
            this.remote = remote;
        }

        @Override
        public void createRoom(
                LiveKitCredentials credentials,
                String roomName,
                UUID battleId,
                int emptyTimeoutSeconds,
                int departureTimeoutSeconds,
                int maximumParticipants) {
            created.add(roomName);
        }

        @Override
        public void removeParticipant(LiveKitCredentials credentials, String roomName, String participantIdentity) {}

        @Override
        public void deleteRoom(LiveKitCredentials credentials, String roomName) {
            deleted.add(roomName);
        }

        @Override
        public List<RemoteRoom> listRooms(LiveKitCredentials credentials) {
            return remote;
        }
    }

    private static final class StubBindings implements MediaBindingStore {
        private final List<RoomBinding> active;

        private StubBindings(List<RoomBinding> active) {
            this.active = active;
        }

        @Override
        public RoomBinding roomForBattle(UUID battleId) {
            throw new UnsupportedOperationException();
        }

        @Override
        public ParticipantBinding participantForBattle(UUID battleId, UUID accountId, String seat) {
            throw new UnsupportedOperationException();
        }

        @Override
        public java.util.Optional<RoomBinding> findRoom(UUID battleId) {
            return java.util.Optional.empty();
        }

        @Override
        public java.util.Optional<ParticipantBinding> findParticipant(UUID battleId, UUID accountId) {
            return java.util.Optional.empty();
        }

        @Override
        public List<RoomBinding> findRoomsForActiveBattles() {
            return active;
        }

        @Override
        public void markParticipantRevoked(UUID battleId, UUID accountId, Instant revokedAt) {}

        @Override
        public void markRoomClosed(UUID battleId, Instant closedAt) {}
    }
}
