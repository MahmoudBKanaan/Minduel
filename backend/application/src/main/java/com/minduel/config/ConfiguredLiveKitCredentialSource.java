package com.minduel.config;

import com.minduel.battle.application.media.LiveKitCredentialSource;
import com.minduel.battle.application.media.MediaGrantPort;
import java.util.List;
import java.util.Objects;

/** Resolves validated local/server LiveKit and ICE settings without exposing secrets to clients. */
final class ConfiguredLiveKitCredentialSource implements LiveKitCredentialSource {
    private final RuntimeProperties.LiveKit liveKit;
    private final RuntimeProperties.Turn turn;
    private final boolean staticTurnCredentialsAllowed;

    ConfiguredLiveKitCredentialSource(RuntimeProperties.LiveKit liveKit, RuntimeProperties.Turn turn) {
        this(liveKit, turn, true);
    }

    ConfiguredLiveKitCredentialSource(
            RuntimeProperties.LiveKit liveKit, RuntimeProperties.Turn turn, boolean staticTurnCredentialsAllowed) {
        this.liveKit = Objects.requireNonNull(liveKit, "liveKit");
        this.turn = Objects.requireNonNull(turn, "turn");
        this.staticTurnCredentialsAllowed = staticTurnCredentialsAllowed;
    }

    @Override
    public LiveKitCredentials resolve() {
        if (!staticTurnCredentialsAllowed) {
            throw new IllegalStateException("static TURN credentials are restricted to local/test profiles");
        }
        return new LiveKitCredentials(
                liveKit.apiKey(),
                liveKit.apiSecret(),
                liveKit.controlUrl(),
                liveKit.signalingUrl(),
                turn.urls().stream()
                        .map(url -> new MediaGrantPort.IceServer(List.of(url), turn.username(), turn.password()))
                        .toList());
    }
}
