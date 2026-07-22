package com.minduel.battle.infrastructure.livekit;

import com.minduel.battle.application.media.LiveKitCredentialSource;
import com.minduel.battle.application.media.LiveKitCredentialSource.LiveKitCredentials;
import com.minduel.battle.application.media.MediaGrantClaims;
import com.minduel.battle.application.media.MediaGrantPort;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

/**
 * LiveKit media-plane adapter (KB D-034 / §24).
 *
 * <p>Loads server API credentials from {@link LiveKitCredentialSource} (secret manager), creates one
 * room per battle and issues short-lived, room-scoped, audio-capable participant grants without
 * recording/egress/admin privileges.
 */
@Component
public final class LiveKitMediaGrantAdapter implements MediaGrantPort {
    private static final String HMAC = "HmacSHA256";
    /** Matches LiveKit room.max_participants for Minduel battles (KB two-person rooms). */
    public static final int MAX_PARTICIPANTS_PER_ROOM = 2;

    private final LiveKitCredentialSource credentials;
    private final Clock clock;
    private final ObjectMapper json;
    private final Map<UUID, MediaRoom> roomsByBattle = new ConcurrentHashMap<>();
    private final Map<String, Set<String>> revokedIdentitiesByRoom = new ConcurrentHashMap<>();
    /** roomName → active participant identities (max {@link #MAX_PARTICIPANTS_PER_ROOM}). */
    private final Map<String, Set<String>> activeIdentitiesByRoom = new ConcurrentHashMap<>();

    public LiveKitMediaGrantAdapter(LiveKitCredentialSource credentials, Clock clock) {
        this(credentials, clock, new ObjectMapper());
    }

    public LiveKitMediaGrantAdapter(LiveKitCredentialSource credentials, Clock clock, ObjectMapper json) {
        this.credentials = Objects.requireNonNull(credentials, "credentials");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.json = Objects.requireNonNull(json, "json");
    }

    @Override
    public MediaRoom createRoom(CreateRoomCommand command) {
        Objects.requireNonNull(command, "command");
        LiveKitCredentials creds = credentials.resolve();
        return roomsByBattle.computeIfAbsent(
                command.battleId(),
                battleId -> {
                    activeIdentitiesByRoom.putIfAbsent(command.roomName(), ConcurrentHashMap.newKeySet());
                    return new MediaRoom(
                            battleId, command.roomName(), clock.instant(), creds.serverUrl());
                });
    }

    @Override
    public ParticipantGrant issueParticipantGrant(IssueParticipantGrantCommand command) {
        Objects.requireNonNull(command, "command");
        MediaRoom room = roomsByBattle.get(command.battleId());
        if (room == null || !room.roomName().equals(command.roomName())) {
            throw new IllegalStateException("room not created for battle " + command.battleId());
        }
        Set<String> revoked = revokedIdentitiesByRoom.get(command.roomName());
        if (revoked != null && revoked.contains(command.participantIdentity())) {
            throw new IllegalStateException("participant grant revoked");
        }

        Set<String> active = activeIdentitiesByRoom.computeIfAbsent(
                command.roomName(), roomName -> ConcurrentHashMap.newKeySet());
        if (!active.contains(command.participantIdentity())
                && active.size() >= MAX_PARTICIPANTS_PER_ROOM) {
            throw new IllegalStateException(
                    "room participant limit " + MAX_PARTICIPANTS_PER_ROOM + " exceeded");
        }

        LiveKitCredentials creds = credentials.resolve();
        Instant now = clock.instant();
        Instant expiresAt = now.plus(command.timeToLive());
        MediaGrantClaims claims = MediaGrantClaims.battleAudioOnly(
                command.participantIdentity(),
                command.seat(),
                command.roomName(),
                expiresAt);
        // Re-validate against supplied claims (must not elevate privileges)
        if (command.claims().canRecord()
                || command.claims().canEgress()
                || command.claims().roomAdmin()) {
            throw new IllegalArgumentException("elevated media privileges are forbidden");
        }

        String token = signAccessToken(creds, claims, now, expiresAt);
        active.add(command.participantIdentity());
        return new ParticipantGrant(
                command.roomName(),
                command.participantIdentity(),
                token,
                expiresAt,
                creds.serverUrl(),
                creds.iceServers());
    }

    @Override
    public void revokeParticipant(RevokeParticipantCommand command) {
        Objects.requireNonNull(command, "command");
        revokedIdentitiesByRoom
                .computeIfAbsent(command.roomName(), room -> ConcurrentHashMap.newKeySet())
                .add(command.participantIdentity());
        Set<String> active = activeIdentitiesByRoom.get(command.roomName());
        if (active != null) {
            active.remove(command.participantIdentity());
        }
    }

    @Override
    public void closeRoom(CloseRoomCommand command) {
        Objects.requireNonNull(command, "command");
        roomsByBattle.remove(command.battleId());
        revokedIdentitiesByRoom.remove(command.roomName());
        activeIdentitiesByRoom.remove(command.roomName());
    }

    /** Test helper: whether a room is currently tracked. */
    public boolean hasRoom(UUID battleId) {
        return roomsByBattle.containsKey(battleId);
    }

    /** Active joined identities for a room (contract tests). */
    public Set<String> activeIdentities(String roomName) {
        Set<String> active = activeIdentitiesByRoom.get(roomName);
        return active == null ? Set.of() : Set.copyOf(active);
    }

    private String signAccessToken(
            LiveKitCredentials creds, MediaGrantClaims claims, Instant nbf, Instant exp) {
        try {
            Map<String, Object> header = Map.of("alg", "HS256", "typ", "JWT");
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("iss", creds.apiKey());
            payload.put("sub", claims.participantIdentity());
            payload.put("nbf", nbf.getEpochSecond());
            payload.put("exp", exp.getEpochSecond());
            payload.put("name", claims.participantIdentity());
            payload.put("metadata", "{\"seat\":\"" + claims.seat() + "\"}");
            payload.put("video", claims.toLiveKitVideoGrantMap());

            String headerB64 = base64Url(json.writeValueAsBytes(header));
            String payloadB64 = base64Url(json.writeValueAsBytes(payload));
            String signingInput = headerB64 + "." + payloadB64;
            Mac mac = Mac.getInstance(HMAC);
            mac.init(new SecretKeySpec(creds.apiSecret().getBytes(StandardCharsets.UTF_8), HMAC));
            String signature = base64Url(mac.doFinal(signingInput.getBytes(StandardCharsets.UTF_8)));
            return signingInput + "." + signature;
        } catch (Exception ex) {
            throw new IllegalStateException("failed to sign LiveKit access token", ex);
        }
    }

    private static String base64Url(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
