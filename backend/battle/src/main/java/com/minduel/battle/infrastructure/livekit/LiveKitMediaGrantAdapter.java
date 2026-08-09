package com.minduel.battle.infrastructure.livekit;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.minduel.battle.application.media.LiveKitCredentialSource;
import com.minduel.battle.application.media.LiveKitCredentialSource.LiveKitCredentials;
import com.minduel.battle.application.media.MediaAdmissionPolicy;
import com.minduel.battle.application.media.MediaGrantClaims;
import com.minduel.battle.application.media.MediaGrantPort;
import com.minduel.battle.observability.MediaOperationalMetricService;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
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
    public static final int MAX_PARTICIPANTS_PER_ROOM = MediaAdmissionPolicy.MINDUEL_PARTICIPANTS_PER_ROOM;

    public static final int DEFAULT_MAX_ACTIVE_ROOMS = 10_000;
    public static final Duration MAX_GRANT_TTL = Duration.ofMinutes(5);

    private final LiveKitCredentialSource credentials;
    private final Clock clock;
    private final ObjectMapper json;
    private final LiveKitRoomServiceGateway roomService;
    private final MediaAdmissionPolicy admission;
    private final MediaOperationalMetricService metrics;
    private final Map<UUID, MediaRoom> roomsByBattle = new ConcurrentHashMap<>();
    private final Map<String, Set<String>> revokedIdentitiesByRoom = new ConcurrentHashMap<>();
    /** roomName → active participant identities (max {@link #MAX_PARTICIPANTS_PER_ROOM}). */
    private final Map<String, Set<String>> activeIdentitiesByRoom = new ConcurrentHashMap<>();

    public LiveKitMediaGrantAdapter(LiveKitCredentialSource credentials, Clock clock) {
        this(
                credentials,
                clock,
                new ObjectMapper(),
                MediaAdmissionPolicy.localDefaults(),
                LiveKitRoomServiceGateway.noOp(),
                MediaOperationalMetricService.inMemory());
    }

    public LiveKitMediaGrantAdapter(LiveKitCredentialSource credentials, Clock clock, ObjectMapper json) {
        this(
                credentials,
                clock,
                json,
                MediaAdmissionPolicy.localDefaults(),
                LiveKitRoomServiceGateway.noOp(),
                MediaOperationalMetricService.inMemory());
    }

    public LiveKitMediaGrantAdapter(
            LiveKitCredentialSource credentials, Clock clock, ObjectMapper json, int maximumActiveRooms) {
        this(
                credentials,
                clock,
                json,
                new MediaAdmissionPolicy(
                        true,
                        maximumActiveRooms,
                        MAX_PARTICIPANTS_PER_ROOM,
                        MediaAdmissionPolicy.DEFAULT_MAXIMUM_SESSION_DURATION),
                LiveKitRoomServiceGateway.noOp(),
                MediaOperationalMetricService.inMemory());
    }

    @org.springframework.beans.factory.annotation.Autowired
    public LiveKitMediaGrantAdapter(
            LiveKitCredentialSource credentials,
            Clock clock,
            LiveKitRoomServiceGateway roomService,
            MediaAdmissionPolicy admission,
            MediaOperationalMetricService metrics) {
        this(credentials, clock, new ObjectMapper(), admission, roomService, metrics);
    }

    LiveKitMediaGrantAdapter(
            LiveKitCredentialSource credentials,
            Clock clock,
            ObjectMapper json,
            MediaAdmissionPolicy admission,
            LiveKitRoomServiceGateway roomService,
            MediaOperationalMetricService metrics) {
        this.credentials = Objects.requireNonNull(credentials, "credentials");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.json = Objects.requireNonNull(json, "json");
        this.roomService = Objects.requireNonNull(roomService, "roomService");
        this.admission = Objects.requireNonNull(admission, "admission");
        this.metrics = Objects.requireNonNull(metrics, "metrics");
    }

    @Override
    public synchronized MediaRoom createRoom(CreateRoomCommand command) {
        Objects.requireNonNull(command, "command");
        MediaRoom existing = roomsByBattle.get(command.battleId());
        if (existing != null) {
            if (!existing.roomName().equals(command.roomName())) {
                throw new IllegalStateException("battle is already bound to another room");
            }
            return existing;
        }
        if (!admission.newGrantsEnabled()) {
            metrics.roomCreation("rejected_kill_switch");
            throw new IllegalStateException("KS-AUDIO blocks new media rooms");
        }
        if (roomsByBattle.size() >= admission.maximumActiveRooms()) {
            metrics.roomCreation("rejected_capacity");
            throw new IllegalStateException("new media room capacity reached");
        }
        if (roomsByBattle.values().stream().anyMatch(room -> room.roomName().equals(command.roomName()))) {
            throw new IllegalStateException("room name is already bound to another battle");
        }
        LiveKitCredentials creds = credentials.resolve();
        try {
            roomService.createRoom(
                    creds, command.roomName(), command.battleId(), 60, 20, admission.maximumParticipantsPerRoom());
        } catch (RuntimeException failure) {
            metrics.roomCreation("failure");
            throw failure;
        }
        activeIdentitiesByRoom.putIfAbsent(command.roomName(), ConcurrentHashMap.newKeySet());
        MediaRoom room = new MediaRoom(command.battleId(), command.roomName(), clock.instant(), creds.signalingUrl());
        roomsByBattle.put(command.battleId(), room);
        metrics.roomCreation("success");
        metrics.activeRooms(roomsByBattle.size());
        return room;
    }

    @Override
    public void authorizeParticipant(IssueParticipantGrantCommand command) {
        Objects.requireNonNull(command, "command");
        Set<String> revoked = revokedIdentitiesByRoom.get(command.roomName());
        if (revoked != null) {
            revoked.remove(command.participantIdentity());
        }
    }

    @Override
    public synchronized ParticipantGrant issueParticipantGrant(IssueParticipantGrantCommand command) {
        Objects.requireNonNull(command, "command");
        if (!admission.newGrantsEnabled()) {
            metrics.grantIssuance("rejected_kill_switch");
            throw new IllegalStateException("KS-AUDIO blocks new media grants");
        }
        if (command.timeToLive().compareTo(MAX_GRANT_TTL) > 0) {
            throw new IllegalArgumentException("participant grant exceeds five-minute maximum");
        }
        MediaRoom room = roomsByBattle.get(command.battleId());
        if (room == null || !room.roomName().equals(command.roomName())) {
            throw new IllegalStateException("room not created for battle " + command.battleId());
        }
        if (!room.createdAt().plus(admission.maximumSessionDuration()).isAfter(clock.instant())) {
            expireRoom(room);
            metrics.grantIssuance("rejected_expired");
            throw new IllegalStateException("maximum media session duration reached");
        }
        Set<String> revoked = revokedIdentitiesByRoom.get(command.roomName());
        if (revoked != null && revoked.contains(command.participantIdentity())) {
            throw new IllegalStateException("participant grant revoked");
        }

        Set<String> active =
                activeIdentitiesByRoom.computeIfAbsent(command.roomName(), roomName -> ConcurrentHashMap.newKeySet());
        if (!active.contains(command.participantIdentity())
                && active.size() >= admission.maximumParticipantsPerRoom()) {
            metrics.grantIssuance("rejected_capacity");
            throw new IllegalStateException(
                    "room participant limit " + admission.maximumParticipantsPerRoom() + " exceeded");
        }

        LiveKitCredentials creds = credentials.resolve();
        Instant now = clock.instant();
        Instant expiresAt = now.plus(command.timeToLive());
        MediaGrantClaims claims = MediaGrantClaims.battleAudioOnly(
                command.participantIdentity(), command.seat(), command.roomName(), expiresAt);
        // Re-validate against supplied claims (must not elevate privileges)
        if (command.claims().canRecord()
                || command.claims().canEgress()
                || command.claims().roomAdmin()) {
            throw new IllegalArgumentException("elevated media privileges are forbidden");
        }

        String token = signAccessToken(creds, claims, now, expiresAt);
        active.add(command.participantIdentity());
        metrics.grantIssuance("success");
        return new ParticipantGrant(
                command.roomName(),
                command.participantIdentity(),
                token,
                expiresAt,
                creds.signalingUrl(),
                creds.iceServers());
    }

    @Override
    public synchronized void revokeParticipant(RevokeParticipantCommand command) {
        Objects.requireNonNull(command, "command");
        roomService.removeParticipant(credentials.resolve(), command.roomName(), command.participantIdentity());
        revokedIdentitiesByRoom
                .computeIfAbsent(command.roomName(), room -> ConcurrentHashMap.newKeySet())
                .add(command.participantIdentity());
        Set<String> active = activeIdentitiesByRoom.get(command.roomName());
        if (active != null) {
            active.remove(command.participantIdentity());
        }
        metrics.participantDisconnect("revoked");
    }

    @Override
    public synchronized void closeRoom(CloseRoomCommand command) {
        Objects.requireNonNull(command, "command");
        MediaRoom room = roomsByBattle.get(command.battleId());
        try {
            roomService.deleteRoom(credentials.resolve(), command.roomName());
            metrics.roomCleanup("success");
        } catch (RuntimeException failure) {
            metrics.roomCleanup("failure");
            throw failure;
        }
        removeRoomState(command.battleId(), command.roomName(), room);
    }

    /** Periodic local cleanup for rooms that exceed the configured media-session duration. */
    @org.springframework.scheduling.annotation.Scheduled(fixedDelay = 30_000L)
    public synchronized int closeExpiredRooms() {
        int closed = 0;
        for (MediaRoom room : List.copyOf(roomsByBattle.values())) {
            if (!room.createdAt().plus(admission.maximumSessionDuration()).isAfter(clock.instant())) {
                expireRoom(room);
                closed++;
            }
        }
        return closed;
    }

    /** Test helper: whether a room is currently tracked. */
    public boolean hasRoom(UUID battleId) {
        return roomsByBattle.containsKey(battleId);
    }

    public int activeRoomCount() {
        return roomsByBattle.size();
    }

    /** Active joined identities for a room (contract tests). */
    public Set<String> activeIdentities(String roomName) {
        Set<String> active = activeIdentitiesByRoom.get(roomName);
        return active == null ? Set.of() : Set.copyOf(active);
    }

    private void expireRoom(MediaRoom room) {
        try {
            roomService.deleteRoom(credentials.resolve(), room.roomName());
            metrics.roomCleanup("success");
            metrics.participantDisconnect("session_expired");
        } catch (RuntimeException failure) {
            metrics.roomCleanup("failure");
            throw failure;
        }
        removeRoomState(room.battleId(), room.roomName(), room);
    }

    private void removeRoomState(UUID battleId, String roomName, MediaRoom room) {
        roomsByBattle.remove(battleId);
        revokedIdentitiesByRoom.remove(roomName);
        activeIdentitiesByRoom.remove(roomName);
        if (room != null) {
            metrics.sessionDuration(Duration.between(room.createdAt(), clock.instant()));
        }
        metrics.activeRooms(roomsByBattle.size());
    }

    private String signAccessToken(LiveKitCredentials creds, MediaGrantClaims claims, Instant nbf, Instant exp) {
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
