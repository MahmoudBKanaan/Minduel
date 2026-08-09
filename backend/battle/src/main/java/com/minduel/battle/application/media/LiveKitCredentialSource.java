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
            URI controlUrl,
            URI signalingUrl,
            List<MediaGrantPort.IceServer> iceServers) {
        public LiveKitCredentials(
                String apiKey, String apiSecret, URI signalingUrl, List<MediaGrantPort.IceServer> iceServers) {
            this(apiKey, apiSecret, inferredControlUrl(signalingUrl), signalingUrl, iceServers);
        }

        public LiveKitCredentials {
            Objects.requireNonNull(apiKey, "apiKey");
            Objects.requireNonNull(apiSecret, "apiSecret");
            Objects.requireNonNull(controlUrl, "controlUrl");
            Objects.requireNonNull(signalingUrl, "signalingUrl");
            iceServers = List.copyOf(Objects.requireNonNull(iceServers, "iceServers"));
            if (apiKey.isBlank() || apiSecret.isBlank()) {
                throw new IllegalArgumentException("LiveKit API key and secret are required");
            }
            if (!isScheme(controlUrl, "http", "https")) {
                throw new IllegalArgumentException("LiveKit controlUrl must use http or https");
            }
            if (!isScheme(signalingUrl, "ws", "wss")) {
                throw new IllegalArgumentException("LiveKit signalingUrl must use ws or wss");
            }
            if (iceServers.isEmpty()) {
                throw new IllegalArgumentException("at least one ICE server is required");
            }
        }

        private static URI inferredControlUrl(URI signalingUrl) {
            Objects.requireNonNull(signalingUrl, "signalingUrl");
            String scheme = "wss".equalsIgnoreCase(signalingUrl.getScheme()) ? "https" : "http";
            try {
                return new URI(
                        scheme,
                        signalingUrl.getUserInfo(),
                        signalingUrl.getHost(),
                        signalingUrl.getPort(),
                        signalingUrl.getPath(),
                        signalingUrl.getQuery(),
                        signalingUrl.getFragment());
            } catch (java.net.URISyntaxException exception) {
                throw new IllegalArgumentException("invalid LiveKit signaling URL", exception);
            }
        }

        private static boolean isScheme(URI value, String... allowed) {
            for (String scheme : allowed) {
                if (scheme.equalsIgnoreCase(value.getScheme())) {
                    return true;
                }
            }
            return false;
        }
    }
}
