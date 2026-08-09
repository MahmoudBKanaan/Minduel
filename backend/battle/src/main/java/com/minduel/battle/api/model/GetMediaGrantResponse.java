package com.minduel.battle.api.model;

import jakarta.annotation.Generated;
import java.net.URI;
import java.time.OffsetDateTime;
import java.util.List;

@Generated("minduel-openapi-contract")
public record GetMediaGrantResponse(
        URI serverUrl,
        String roomName,
        String participantToken,
        OffsetDateTime expiresAt,
        String e2eeEnvelope,
        List<IceServer> iceServers) {
    public GetMediaGrantResponse {
        iceServers = List.copyOf(iceServers);
    }

    @Override
    public String toString() {
        return "GetMediaGrantResponse(serverUrl=" + serverUrl + ", credentials=REDACTED)";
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
