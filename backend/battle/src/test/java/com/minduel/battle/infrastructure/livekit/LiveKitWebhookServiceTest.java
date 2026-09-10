package com.minduel.battle.infrastructure.livekit;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.google.protobuf.util.JsonFormat;
import com.minduel.battle.application.ConnectBattleParticipantUseCase;
import com.minduel.battle.application.media.LiveKitCredentialSource;
import com.minduel.battle.application.media.MediaAccountEligibilityPort;
import com.minduel.battle.application.media.MediaBindingStore;
import com.minduel.battle.application.media.MediaGrantPort;
import com.minduel.battle.application.media.MediaLifecycleService;
import io.livekit.server.AccessToken;
import java.net.URI;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import livekit.LivekitModels;
import livekit.LivekitWebhook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

final class LiveKitWebhookServiceTest {
    private static final String API_KEY = "local-api-key";
    private static final String API_SECRET = "synthetic-local-api-secret-at-least-32-characters";
    private static final UUID BATTLE_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID ACCOUNT_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final String ROOM = "mr_aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";
    private static final String IDENTITY = "mp_bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb";

    private ConnectBattleParticipantUseCase connections;
    private MediaLifecycleService lifecycle;
    private LiveKitWebhookService service;

    @BeforeEach
    void setUp() {
        MediaBindingStore bindings = mock(MediaBindingStore.class);
        when(bindings.findRoomByName(ROOM))
                .thenReturn(Optional.of(new MediaBindingStore.RoomBinding(BATTLE_ID, ROOM, Instant.EPOCH)));
        when(bindings.findParticipantByIdentity(IDENTITY))
                .thenReturn(Optional.of(
                        new MediaBindingStore.ParticipantBinding(BATTLE_ID, ACCOUNT_ID, "A", IDENTITY, Instant.EPOCH)));
        LiveKitCredentialSource credentialSource = () -> new LiveKitCredentialSource.LiveKitCredentials(
                API_KEY,
                API_SECRET,
                URI.create("http://livekit:7880"),
                URI.create("wss://livekit.minduel.local"),
                List.of(new MediaGrantPort.IceServer(
                        List.of(URI.create("turns:turn.minduel.local:5349?transport=tcp")), "user", "credential")));
        connections = mock(ConnectBattleParticipantUseCase.class);
        lifecycle = mock(MediaLifecycleService.class);
        MediaAccountEligibilityPort eligibility = ignored -> true;
        service = new LiveKitWebhookService(credentialSource, bindings, eligibility, connections, lifecycle);
    }

    @Test
    void signatureVerifiedParticipantJoinedConfirmsMediaPresence() throws Exception {
        SignedWebhook signed = signed("participant_joined", false, LivekitModels.TrackType.AUDIO);

        var outcome = service.receive(signed.body(), signed.authorization());

        assertTrue(outcome.applied());
        verify(connections)
                .confirmMediaPresence(
                        org.mockito.ArgumentMatchers.eq(BATTLE_ID),
                        org.mockito.ArgumentMatchers.eq(ACCOUNT_ID),
                        org.mockito.ArgumentMatchers.any(UUID.class));
    }

    @Test
    void signatureVerifiedParticipantLeftRemovesMediaPresence() throws Exception {
        SignedWebhook signed = signed("participant_left", false, LivekitModels.TrackType.AUDIO);

        service.receive(signed.body(), signed.authorization());

        verify(connections)
                .confirmMediaAbsence(
                        org.mockito.ArgumentMatchers.eq(BATTLE_ID),
                        org.mockito.ArgumentMatchers.eq(ACCOUNT_ID),
                        org.mockito.ArgumentMatchers.any(UUID.class));
    }

    @Test
    void roomFinishedClearsAllConfirmedPresence() throws Exception {
        SignedWebhook signed = signed("room_finished", false, LivekitModels.TrackType.AUDIO);

        service.receive(signed.body(), signed.authorization());

        verify(connections)
                .confirmRoomFinished(
                        org.mockito.ArgumentMatchers.eq(BATTLE_ID), org.mockito.ArgumentMatchers.any(UUID.class));
    }

    @Test
    void videoTrackDoesNotCreateAudioReadiness() throws Exception {
        SignedWebhook signed = signed("track_published", true, LivekitModels.TrackType.VIDEO);

        var outcome = service.receive(signed.body(), signed.authorization());

        assertFalse(outcome.applied());
        verifyNoInteractions(connections, lifecycle);
    }

    @Test
    void tamperedBodyIsRejectedBeforeAnyStateMutation() throws Exception {
        SignedWebhook signed = signed("participant_joined", false, LivekitModels.TrackType.AUDIO);

        assertThrows(
                com.minduel.battle.application.media.LiveKitWebhookPort.InvalidWebhookException.class,
                () -> service.receive(
                        signed.body().replace("participant_joined", "participant_left"), signed.authorization()));
        verifyNoInteractions(connections, lifecycle);
    }

    private static SignedWebhook signed(String eventType, boolean includeTrack, LivekitModels.TrackType trackType)
            throws Exception {
        LivekitWebhook.WebhookEvent.Builder event = LivekitWebhook.WebhookEvent.newBuilder()
                .setEvent(eventType)
                .setId("EV_test_" + eventType)
                .setRoom(LivekitModels.Room.newBuilder().setName(ROOM))
                .setParticipant(LivekitModels.ParticipantInfo.newBuilder().setIdentity(IDENTITY));
        if (includeTrack) {
            event.setTrack(LivekitModels.TrackInfo.newBuilder()
                    .setType(trackType)
                    .setMimeType(trackType == LivekitModels.TrackType.AUDIO ? "audio/opus" : "video/VP8"));
        }
        String body = JsonFormat.printer().print(event.build());
        byte[] digest =
                MessageDigest.getInstance("SHA-256").digest(body.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        AccessToken token = new AccessToken(API_KEY, API_SECRET);
        token.setSha256(Base64.getEncoder().encodeToString(digest));
        token.setTtl(60_000L);
        return new SignedWebhook(body, token.toJwt());
    }

    private record SignedWebhook(String body, String authorization) {}
}
