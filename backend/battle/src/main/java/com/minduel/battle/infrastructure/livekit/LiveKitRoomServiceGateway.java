package com.minduel.battle.infrastructure.livekit;

import com.minduel.battle.application.media.LiveKitCredentialSource.LiveKitCredentials;
import java.util.List;
import java.util.UUID;

/** Authoritative LiveKit Room Service boundary used before a local media room is recorded. */
public interface LiveKitRoomServiceGateway {
    void createRoom(
            LiveKitCredentials credentials,
            String roomName,
            UUID battleId,
            int emptyTimeoutSeconds,
            int departureTimeoutSeconds,
            int maximumParticipants);

    void removeParticipant(LiveKitCredentials credentials, String roomName, String participantIdentity);

    void deleteRoom(LiveKitCredentials credentials, String roomName);

    List<RemoteRoom> listRooms(LiveKitCredentials credentials);

    record RemoteRoom(String name, String metadata) {}

    static LiveKitRoomServiceGateway noOp() {
        return new LiveKitRoomServiceGateway() {
            @Override
            public void createRoom(
                    LiveKitCredentials credentials,
                    String roomName,
                    UUID battleId,
                    int emptyTimeoutSeconds,
                    int departureTimeoutSeconds,
                    int maximumParticipants) {}

            @Override
            public void removeParticipant(
                    LiveKitCredentials credentials, String roomName, String participantIdentity) {}

            @Override
            public void deleteRoom(LiveKitCredentials credentials, String roomName) {}

            @Override
            public List<RemoteRoom> listRooms(LiveKitCredentials credentials) {
                return List.of();
            }
        };
    }
}
