package com.minduel.battle.infrastructure.livekit;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.minduel.battle.application.media.LiveKitCredentialSource;
import com.minduel.battle.application.media.LiveKitCredentialSource.LiveKitCredentials;
import com.minduel.battle.application.media.MediaBindingStore;
import com.minduel.battle.application.media.MediaBindingStore.RoomBinding;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/** Reconciles durable eligible battle bindings with the self-hosted LiveKit room inventory. */
@Component
public final class LiveKitRoomReconciler {
    private static final Pattern MANAGED_ROOM = Pattern.compile("^mr_[0-9a-f]{32}$");
    private final MediaBindingStore bindings;
    private final LiveKitRoomServiceGateway rooms;
    private final LiveKitCredentialSource credentials;
    private final ObjectMapper json;

    LiveKitRoomReconciler(
            MediaBindingStore bindings,
            LiveKitRoomServiceGateway rooms,
            LiveKitCredentialSource credentials,
            ObjectMapper json) {
        this.bindings = bindings;
        this.rooms = rooms;
        this.credentials = credentials;
        this.json = json;
    }

    public ReconciliationReport reconcile() {
        LiveKitCredentials resolved = credentials.resolve();
        Map<String, RoomBinding> expected = new HashMap<>();
        for (RoomBinding binding : bindings.findRoomsForActiveBattles()) {
            expected.put(binding.roomName(), binding);
        }
        Map<String, LiveKitRoomServiceGateway.RemoteRoom> remote = new HashMap<>();
        for (LiveKitRoomServiceGateway.RemoteRoom room : rooms.listRooms(resolved)) {
            if (MANAGED_ROOM.matcher(room.name()).matches()) {
                remote.put(room.name(), room);
            }
        }

        int deleted = 0;
        for (LiveKitRoomServiceGateway.RemoteRoom room : remote.values()) {
            RoomBinding binding = expected.get(room.name());
            if (binding == null || !binding.battleId().equals(metadataBattleId(room.metadata()))) {
                rooms.deleteRoom(resolved, room.name());
                deleted++;
            }
        }

        int created = 0;
        for (RoomBinding binding : expected.values()) {
            LiveKitRoomServiceGateway.RemoteRoom room = remote.get(binding.roomName());
            if (room == null || !binding.battleId().equals(metadataBattleId(room.metadata()))) {
                rooms.createRoom(resolved, binding.roomName(), binding.battleId(), 60, 20, 2);
                created++;
            }
        }
        return new ReconciliationReport(expected.size(), created, deleted);
    }

    private UUID metadataBattleId(String metadata) {
        if (metadata == null || metadata.length() > 256) {
            return null;
        }
        try {
            String value = json.readTree(metadata).path("battleId").asText(null);
            return value == null ? null : UUID.fromString(value);
        } catch (RuntimeException | java.io.IOException invalid) {
            return null;
        }
    }

    public record ReconciliationReport(int eligibleBindings, int createdRooms, int deletedRooms) {}
}
