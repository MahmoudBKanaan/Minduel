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

    public record IceServer(List<URI> urls, String username, String credential) {
        public IceServer {
            urls = List.copyOf(urls);
        }
    }
}
