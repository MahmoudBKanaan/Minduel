package com.minduel.battle.application.media;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Media-plane operations for battle audio (KB D-018 / D-034 / §24).
 *
 * <p>One LiveKit room per battle; participant grants are short-lived, room-scoped and audio-only.
 */
public interface MediaGrantPort {

    /**
     * Creates (or returns the existing) room for a battle.
     *
     * @return room metadata including stable room name
     */
    MediaRoom createRoom(CreateRoomCommand command);

    /**
     * Authorizes a fresh application-approved grant after any earlier token was revoked.
     *
     * <p>Adapters may use this boundary to clear a revocation tombstone; it does not itself issue a
     * token.
     */
    default void authorizeParticipant(IssueParticipantGrantCommand command) {}

    /** Issues a short-lived participant grant token for one authenticated seat. */
    ParticipantGrant issueParticipantGrant(IssueParticipantGrantCommand command);

    /** Revokes a single participant from the battle room (kick / invalidate active grant). */
    void revokeParticipant(RevokeParticipantCommand command);

    /** Closes the battle room and releases media-plane resources. */
    void closeRoom(CloseRoomCommand command);

    record CreateRoomCommand(UUID battleId, String roomName) {
        public CreateRoomCommand {
            Objects.requireNonNull(battleId, "battleId");
            Objects.requireNonNull(roomName, "roomName");
            if (roomName.isBlank() || roomName.length() > 128) {
                throw new IllegalArgumentException("roomName must contain 1..128 characters");
            }
        }
    }

    record IssueParticipantGrantCommand(
            UUID battleId,
            String roomName,
            String participantIdentity,
            String seat,
            Duration timeToLive,
            MediaGrantClaims claims) {
        public IssueParticipantGrantCommand {
            Objects.requireNonNull(battleId, "battleId");
            Objects.requireNonNull(roomName, "roomName");
            Objects.requireNonNull(participantIdentity, "participantIdentity");
            Objects.requireNonNull(seat, "seat");
            Objects.requireNonNull(timeToLive, "timeToLive");
            Objects.requireNonNull(claims, "claims");
            if (timeToLive.isNegative() || timeToLive.isZero() || timeToLive.compareTo(Duration.ofMinutes(5)) > 0) {
                throw new IllegalArgumentException("grant TTL must be between 1s and 5m");
            }
            if (!claims.roomName().equals(roomName)) {
                throw new IllegalArgumentException("claims roomName must match command roomName");
            }
            if (!claims.participantIdentity().equals(participantIdentity)) {
                throw new IllegalArgumentException("claims identity must match command identity");
            }
        }
    }

    record RevokeParticipantCommand(UUID battleId, String roomName, String participantIdentity) {
        public RevokeParticipantCommand {
            Objects.requireNonNull(battleId, "battleId");
            Objects.requireNonNull(roomName, "roomName");
            Objects.requireNonNull(participantIdentity, "participantIdentity");
        }
    }

    record CloseRoomCommand(UUID battleId, String roomName) {
        public CloseRoomCommand {
            Objects.requireNonNull(battleId, "battleId");
            Objects.requireNonNull(roomName, "roomName");
        }
    }

    record MediaRoom(UUID battleId, String roomName, Instant createdAt, URI serverUrl) {
        public MediaRoom {
            Objects.requireNonNull(battleId, "battleId");
            Objects.requireNonNull(roomName, "roomName");
            Objects.requireNonNull(createdAt, "createdAt");
            Objects.requireNonNull(serverUrl, "serverUrl");
        }
    }

    record ParticipantGrant(
            String roomName,
            String participantIdentity,
            String participantToken,
            Instant expiresAt,
            URI serverUrl,
            List<IceServer> iceServers) {
        public ParticipantGrant {
            Objects.requireNonNull(roomName, "roomName");
            Objects.requireNonNull(participantIdentity, "participantIdentity");
            Objects.requireNonNull(participantToken, "participantToken");
            Objects.requireNonNull(expiresAt, "expiresAt");
            Objects.requireNonNull(serverUrl, "serverUrl");
            iceServers = List.copyOf(Objects.requireNonNull(iceServers, "iceServers"));
        }
    }

    record IceServer(List<URI> urls, String username, String credential) {
        public IceServer {
            urls = List.copyOf(Objects.requireNonNull(urls, "urls"));
            if (urls.isEmpty()) {
                throw new IllegalArgumentException("ice server requires at least one URL");
            }
        }
    }
}
