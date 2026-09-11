package com.minduel.battle.application;

import java.net.URI;
import java.time.OffsetDateTime;
import java.util.List;

public record MediaGrantResult(
        URI serverUrl,
        String roomName,
        String participantToken,
        OffsetDateTime expiresAt,
        String e2eeEnvelope,
        List<IceServer> iceServers) {
    public MediaGrantResult {
        iceServers = List.copyOf(iceServers);
    }

    @Override
    public String toString() {
        return "MediaGrantResult(serverUrl=" + serverUrl + ", credentials=REDACTED)";
    }

    public record IceServer(List<URI> urls, String username, String credential) {
        public IceServer {
            urls = List.copyOf(urls);
        }

        @Override
        public String toString() {
            return "IceServer(urls=" + urls.size() + ", credentials=REDACTED)";
        }
    }
}
