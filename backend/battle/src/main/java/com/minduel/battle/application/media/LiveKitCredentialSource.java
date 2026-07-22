package com.minduel.battle.application.media;

import java.net.URI;
import java.util.List;
import java.util.Objects;

/**
 * Resolves LiveKit server API credentials from the secret manager / configuration plane (KB D-034).
 * Implementations must not log secret values.
 */
public interface LiveKitCredentialSource {
    LiveKitCredentials resolve();

    record LiveKitCredentials(
            String apiKey,
            String apiSecret,
            URI serverUrl,
            List<MediaGrantPort.IceServer> iceServers) {
        public LiveKitCredentials {
            Objects.requireNonNull(apiKey, "apiKey");
            Objects.requireNonNull(apiSecret, "apiSecret");
            Objects.requireNonNull(serverUrl, "serverUrl");
            iceServers = List.copyOf(Objects.requireNonNull(iceServers, "iceServers"));
            if (apiKey.isBlank() || apiSecret.isBlank()) {
                throw new IllegalArgumentException("LiveKit API key and secret are required");
            }
            if (!"wss".equalsIgnoreCase(serverUrl.getScheme())) {
                throw new IllegalArgumentException("LiveKit serverUrl must use wss");
            }
            if (iceServers.isEmpty()) {
                throw new IllegalArgumentException("at least one ICE server is required");
            }
        }
    }
}
