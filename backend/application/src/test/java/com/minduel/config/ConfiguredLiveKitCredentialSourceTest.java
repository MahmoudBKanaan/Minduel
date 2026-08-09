package com.minduel.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import java.util.List;
import org.junit.jupiter.api.Test;

final class ConfiguredLiveKitCredentialSourceTest {
    @Test
    void keepsInternalControlAndClientSignalingAddressesSeparate() {
        RuntimeProperties.LiveKit liveKit = new RuntimeProperties.LiveKit(
                URI.create("http://livekit:7880"),
                URI.create("wss://livekit.minduel.local"),
                "local-api-key",
                "synthetic-local-api-secret-at-least-32-characters");
        RuntimeProperties.Turn turn = new RuntimeProperties.Turn(
                List.of(
                        URI.create("turn:turn.minduel.local:3478?transport=udp"),
                        URI.create("turns:turn.minduel.local:5349?transport=tcp")),
                "local-turn-user",
                "synthetic-local-turn-password");

        var credentials = new ConfiguredLiveKitCredentialSource(liveKit, turn).resolve();

        assertThat(credentials.controlUrl()).isEqualTo(URI.create("http://livekit:7880"));
        assertThat(credentials.signalingUrl()).isEqualTo(URI.create("wss://livekit.minduel.local"));
        assertThat(credentials.iceServers()).hasSize(2);
        assertThat(credentials.iceServers()).allSatisfy(server -> {
            assertThat(server.username()).isEqualTo("local-turn-user");
            assertThat(server.credential()).isEqualTo("synthetic-local-turn-password");
        });
    }

    @Test
    void rejectsStaticTurnCredentialProjectionOutsideLocalOrTestProfiles() {
        RuntimeProperties.LiveKit liveKit = new RuntimeProperties.LiveKit(
                URI.create("https://livekit.internal"),
                URI.create("wss://livekit.example.com"),
                "production-api-key",
                "production-api-secret-at-least-32-characters");
        RuntimeProperties.Turn turn = new RuntimeProperties.Turn(
                List.of(URI.create("turns:turn.example.com:5349?transport=tcp")),
                "static-user",
                "static-password-not-production-safe");

        var source = new ConfiguredLiveKitCredentialSource(liveKit, turn, false);

        assertThatThrownBy(source::resolve)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("restricted to local/test profiles");
    }
}
