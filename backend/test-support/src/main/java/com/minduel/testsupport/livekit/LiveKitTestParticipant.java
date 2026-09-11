package com.minduel.testsupport.livekit;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Synthetic Android/test LiveKit participant for integration harnesses (ticket 2171).
 *
 * <p>Mirrors the grant shape used by the backend media plane (room, identity, seat, short-lived
 * token). Tokens are local fakes unless a real grant issuer is injected later.
 */
public final class LiveKitTestParticipant {
    private final String label;
    private final UUID battleId;
    private final String roomName;
    private final String seat;
    private final String identity;
    private final AtomicReference<String> serverUrl = new AtomicReference<>("ws://localhost:7880");
    private final AtomicReference<String> participantToken = new AtomicReference<>();
    private final AtomicReference<Instant> tokenExpiresAt = new AtomicReference<>();
    private final AtomicReference<JoinState> state = new AtomicReference<>(JoinState.DISCONNECTED);

    private LiveKitTestParticipant(String label, UUID battleId, String roomName, String seat, String identity) {
        this.label = Objects.requireNonNull(label, "label");
        this.battleId = Objects.requireNonNull(battleId, "battleId");
        this.roomName = Objects.requireNonNull(roomName, "roomName");
        this.seat = Objects.requireNonNull(seat, "seat");
        this.identity = Objects.requireNonNull(identity, "identity");
    }

    public static LiveKitTestParticipant androidStyle(String label, UUID battleId, String roomName, String seat) {
        String identity = "android-test-" + label.toLowerCase(Locale.ROOT) + "-" + battleId;
        return new LiveKitTestParticipant(label, battleId, roomName, seat, identity);
    }

    public void bindServerUrl(String url) {
        serverUrl.set(Objects.requireNonNull(url, "url"));
    }

    /**
     * Issues a deterministic fake participant token (not a real LiveKit JWT). Suitable for contract
     * tests; full media join against a real server requires a signed grant from the app backend or
     * LiveKit CLI.
     */
    public ParticipantGrant issueFakeGrant(Duration ttl) {
        Objects.requireNonNull(ttl, "ttl");
        if (ttl.isNegative() || ttl.isZero() || ttl.compareTo(Duration.ofMinutes(10)) > 0) {
            throw new IllegalArgumentException("grant TTL must be between 1s and 10m");
        }
        Instant exp = Instant.EPOCH.plusSeconds(1_700_000_000L).plus(ttl);
        String token = "lk-fake." + identity + "." + roomName + "." + exp.getEpochSecond();
        participantToken.set(token);
        tokenExpiresAt.set(exp);
        return new ParticipantGrant(roomName, identity, token, exp, serverUrl.get());
    }

    /** Marks participant as joined after a successful grant (logical join for harness tests). */
    public void markJoined() {
        if (participantToken.get() == null) {
            throw new IllegalStateException("issue a grant before join");
        }
        state.set(JoinState.JOINED);
    }

    public void markDisconnected() {
        state.set(JoinState.DISCONNECTED);
        participantToken.set(null);
        tokenExpiresAt.set(null);
    }

    public String label() {
        return label;
    }

    public UUID battleId() {
        return battleId;
    }

    public String roomName() {
        return roomName;
    }

    public String seat() {
        return seat;
    }

    public String identity() {
        return identity;
    }

    public String serverUrl() {
        return serverUrl.get();
    }

    public JoinState state() {
        return state.get();
    }

    public String participantTokenOrNull() {
        return participantToken.get();
    }

    public enum JoinState {
        DISCONNECTED,
        JOINED
    }

    public record ParticipantGrant(
            String roomName, String participantIdentity, String participantToken, Instant expiresAt, String serverUrl) {
        public ParticipantGrant {
            Objects.requireNonNull(roomName, "roomName");
            Objects.requireNonNull(participantIdentity, "participantIdentity");
            Objects.requireNonNull(participantToken, "participantToken");
            Objects.requireNonNull(expiresAt, "expiresAt");
            Objects.requireNonNull(serverUrl, "serverUrl");
        }
    }
}
