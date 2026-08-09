package com.minduel.battle.infrastructure.livekit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.minduel.battle.application.media.LiveKitCredentialSource.LiveKitCredentials;
import com.minduel.battle.application.media.MediaGrantPort;
import io.livekit.server.RoomServiceClient;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import livekit.LivekitModels;
import org.junit.jupiter.api.Test;
import retrofit2.Call;
import retrofit2.Response;

final class OfficialLiveKitRoomServiceGatewayTest {
    @Test
    void createsTwoParticipantRoomThroughOfficialSdk() throws Exception {
        RoomServiceClient client = mock(RoomServiceClient.class);
        @SuppressWarnings("unchecked")
        Call<LivekitModels.Room> call = mock(Call.class);
        when(client.createRoom(eq("battle-room"), eq(60), eq(2), any(), any(), any(), any(), eq(true), eq(20)))
                .thenReturn(call);
        when(call.execute())
                .thenReturn(Response.success(
                        LivekitModels.Room.newBuilder().setName("battle-room").build()));
        OfficialLiveKitRoomServiceGateway gateway = new OfficialLiveKitRoomServiceGateway((url, key, secret) -> {
            assertEquals("http://livekit:7880", url);
            return client;
        });
        UUID battleId = UUID.randomUUID();

        gateway.createRoom(credentials(), "battle-room", battleId, 60, 20, 2);

        verify(client)
                .createRoom(
                        eq("battle-room"),
                        eq(60),
                        eq(2),
                        any(),
                        eq("{\"battleId\":\"" + battleId + "\"}"),
                        any(),
                        any(),
                        eq(true),
                        eq(20));
        verify(call).execute();
    }

    @Test
    void failsClosedWhenRoomServiceRejectsCreation() throws Exception {
        RoomServiceClient client = mock(RoomServiceClient.class);
        @SuppressWarnings("unchecked")
        Call<LivekitModels.Room> call = mock(Call.class);
        when(client.createRoom(any(), any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(call);
        when(call.execute())
                .thenReturn(Response.error(
                        503,
                        okhttp3.ResponseBody.create(new byte[0], okhttp3.MediaType.get("application/octet-stream"))));
        OfficialLiveKitRoomServiceGateway gateway = new OfficialLiveKitRoomServiceGateway((url, key, secret) -> client);

        assertThrows(
                IllegalStateException.class,
                () -> gateway.createRoom(credentials(), "battle-room", UUID.randomUUID(), 60, 20, 2));
    }

    @Test
    void removesParticipantDeletesRoomAndListsInventoryThroughOfficialSdk() throws Exception {
        RoomServiceClient client = mock(RoomServiceClient.class);
        @SuppressWarnings("unchecked")
        Call<Void> remove = mock(Call.class);
        @SuppressWarnings("unchecked")
        Call<Void> delete = mock(Call.class);
        @SuppressWarnings("unchecked")
        Call<List<LivekitModels.Room>> list = mock(Call.class);
        when(client.removeParticipant("mr_room", "mp_participant")).thenReturn(remove);
        when(client.deleteRoom("mr_room")).thenReturn(delete);
        when(client.listRooms()).thenReturn(list);
        when(remove.execute()).thenReturn(Response.success(null));
        when(delete.execute()).thenReturn(Response.success(null));
        when(list.execute())
                .thenReturn(Response.success(List.of(LivekitModels.Room.newBuilder()
                        .setName("mr_room")
                        .setMetadata("{\"battleId\":\"00000000-0000-0000-0000-000000000001\"}")
                        .build())));
        OfficialLiveKitRoomServiceGateway gateway = new OfficialLiveKitRoomServiceGateway((url, key, secret) -> client);

        gateway.removeParticipant(credentials(), "mr_room", "mp_participant");
        gateway.deleteRoom(credentials(), "mr_room");
        List<LiveKitRoomServiceGateway.RemoteRoom> rooms = gateway.listRooms(credentials());

        verify(remove).execute();
        verify(delete).execute();
        verify(list).execute();
        assertEquals("mr_room", rooms.getFirst().name());
    }

    private static LiveKitCredentials credentials() {
        return new LiveKitCredentials(
                "api-key-test",
                "api-secret-test-value-at-least-32-chars",
                URI.create("http://livekit:7880"),
                URI.create("wss://livekit.minduel.local"),
                List.of(new MediaGrantPort.IceServer(
                        List.of(URI.create("turn:turn.minduel.local:3478")), "turn-user", "turn-password")));
    }
}
