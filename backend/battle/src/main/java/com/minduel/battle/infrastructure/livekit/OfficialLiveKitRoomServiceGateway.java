package com.minduel.battle.infrastructure.livekit;

import com.minduel.battle.application.media.LiveKitCredentialSource.LiveKitCredentials;
import io.livekit.server.RoomServiceClient;
import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import livekit.LivekitModels;
import org.springframework.stereotype.Component;
import retrofit2.Response;

/** Official LiveKit JVM SDK adapter for authoritative room creation. */
@Component
public final class OfficialLiveKitRoomServiceGateway implements LiveKitRoomServiceGateway {
    @FunctionalInterface
    interface ClientFactory {
        RoomServiceClient create(String controlUrl, String apiKey, String apiSecret);
    }

    private final ClientFactory clients;

    public OfficialLiveKitRoomServiceGateway() {
        this((url, key, secret) -> RoomServiceClient.create(url, key, secret, false, builder -> {
            builder.connectTimeout(Duration.ofSeconds(10));
            builder.readTimeout(Duration.ofSeconds(30));
            builder.writeTimeout(Duration.ofSeconds(30));
            builder.callTimeout(Duration.ofSeconds(30));
        }));
    }

    OfficialLiveKitRoomServiceGateway(ClientFactory clients) {
        this.clients = Objects.requireNonNull(clients, "clients");
    }

    @Override
    public void createRoom(
            LiveKitCredentials credentials,
            String roomName,
            UUID battleId,
            int emptyTimeoutSeconds,
            int departureTimeoutSeconds,
            int maximumParticipants) {
        Objects.requireNonNull(credentials, "credentials");
        Objects.requireNonNull(roomName, "roomName");
        Objects.requireNonNull(battleId, "battleId");
        try {
            RoomServiceClient client =
                    clients.create(credentials.controlUrl().toString(), credentials.apiKey(), credentials.apiSecret());
            Response<LivekitModels.Room> response = client.createRoom(
                            roomName,
                            emptyTimeoutSeconds,
                            maximumParticipants,
                            null,
                            "{\"battleId\":\"" + battleId + "\"}",
                            null,
                            null,
                            true,
                            departureTimeoutSeconds)
                    .execute();
            LivekitModels.Room room = response.body();
            if (!response.isSuccessful() || room == null || !roomName.equals(room.getName())) {
                throw new IllegalStateException("LiveKit Room Service rejected room creation: HTTP " + response.code());
            }
        } catch (IOException exception) {
            throw new IllegalStateException("LiveKit Room Service create-room call failed", exception);
        }
    }

    @Override
    public void removeParticipant(LiveKitCredentials credentials, String roomName, String participantIdentity) {
        Objects.requireNonNull(credentials, "credentials");
        requireIdentifier(roomName, "roomName");
        requireIdentifier(participantIdentity, "participantIdentity");
        executeVoid(client(credentials).removeParticipant(roomName, participantIdentity), "remove-participant");
    }

    @Override
    public void deleteRoom(LiveKitCredentials credentials, String roomName) {
        Objects.requireNonNull(credentials, "credentials");
        requireIdentifier(roomName, "roomName");
        executeVoid(client(credentials).deleteRoom(roomName), "delete-room");
    }

    @Override
    public List<RemoteRoom> listRooms(LiveKitCredentials credentials) {
        Objects.requireNonNull(credentials, "credentials");
        try {
            Response<List<LivekitModels.Room>> response =
                    client(credentials).listRooms().execute();
            List<LivekitModels.Room> rooms = response.body();
            if (!response.isSuccessful() || rooms == null) {
                throw new IllegalStateException("LiveKit Room Service rejected list-rooms: HTTP " + response.code());
            }
            return rooms.stream()
                    .map(room -> new RemoteRoom(room.getName(), room.getMetadata()))
                    .toList();
        } catch (IOException exception) {
            throw new IllegalStateException("LiveKit Room Service list-rooms call failed", exception);
        }
    }

    private RoomServiceClient client(LiveKitCredentials credentials) {
        return clients.create(credentials.controlUrl().toString(), credentials.apiKey(), credentials.apiSecret());
    }

    private static void executeVoid(retrofit2.Call<Void> call, String operation) {
        try {
            Response<Void> response = call.execute();
            if (!response.isSuccessful() && response.code() != 404) {
                throw new IllegalStateException(
                        "LiveKit Room Service rejected " + operation + ": HTTP " + response.code());
            }
        } catch (IOException exception) {
            throw new IllegalStateException("LiveKit Room Service " + operation + " call failed", exception);
        }
    }

    private static void requireIdentifier(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " is required");
        }
    }
}
