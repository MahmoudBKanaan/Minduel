package com.minduel.battle.application.media;

import java.time.Instant;
import java.util.Objects;
import java.util.Set;

/**
 * Authorised LiveKit participant claims for a battle media grant (KB §24 / D-018).
 *
 * <p>Allows room join, audio publish and subscribe for the named participant/seat. Recording,
 * egress and room-admin privileges are never granted.
 */
public record MediaGrantClaims(
        boolean roomJoin,
        boolean canPublishAudio,
        boolean canSubscribe,
        String participantIdentity,
        String seat,
        String roomName,
        Instant expiresAt,
        boolean canRecord,
        boolean canEgress,
        boolean roomAdmin) {

    private static final Set<String> SEATS = Set.of("A", "B");

    public MediaGrantClaims {
        Objects.requireNonNull(participantIdentity, "participantIdentity");
        Objects.requireNonNull(seat, "seat");
        Objects.requireNonNull(roomName, "roomName");
        Objects.requireNonNull(expiresAt, "expiresAt");
        if (participantIdentity.isBlank() || participantIdentity.length() > 128) {
            throw new IllegalArgumentException("participantIdentity must contain 1..128 characters");
        }
        if (!SEATS.contains(seat)) {
            throw new IllegalArgumentException("seat must be A or B");
        }
        if (roomName.isBlank() || roomName.length() > 128) {
            throw new IllegalArgumentException("roomName must contain 1..128 characters");
        }
        if (canRecord || canEgress || roomAdmin) {
            throw new IllegalArgumentException(
                    "recording, egress and room-admin privileges must not be granted");
        }
        if (!roomJoin || !canPublishAudio || !canSubscribe) {
            throw new IllegalArgumentException(
                    "battle audio grants require roomJoin, canPublishAudio and canSubscribe");
        }
    }

    /**
     * Builds a battle audio-only grant claim set. Recording/egress/admin are forced off.
     */
    public static MediaGrantClaims battleAudioOnly(
            String participantIdentity, String seat, String roomName, Instant expiresAt) {
        return new MediaGrantClaims(
                true,
                true,
                true,
                participantIdentity,
                seat,
                roomName,
                expiresAt,
                false,
                false,
                false);
    }

    /** Wire-safe map of LiveKit video-grant style privileges (audio-only publish). */
    public java.util.Map<String, Object> toLiveKitVideoGrantMap() {
        java.util.Map<String, Object> grant = new java.util.LinkedHashMap<>();
        grant.put("roomJoin", roomJoin);
        grant.put("room", roomName);
        grant.put("canPublish", canPublishAudio);
        grant.put("canSubscribe", canSubscribe);
        grant.put("canPublishData", false);
        grant.put("canUpdateOwnMetadata", false);
        // Explicit denials — never elevate
        grant.put("roomRecord", false);
        grant.put("roomAdmin", false);
        grant.put("roomCreate", false);
        grant.put("ingressAdmin", false);
        grant.put("hidden", false);
        grant.put("recorder", false);
        return java.util.Map.copyOf(grant);
    }
}
