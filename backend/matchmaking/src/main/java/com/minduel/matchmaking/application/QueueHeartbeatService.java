package com.minduel.matchmaking.application;

import com.minduel.matchmaking.application.port.PresencePort;
import com.minduel.matchmaking.application.port.QueueMembershipPort;
import com.minduel.matchmaking.application.port.SessionValidationPort;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Refreshes queue membership and presence TTL (KB presence / queue-member heartbeat).
 *
 * <p>Only succeeds for an authenticated active session whose expected membership still belongs to
 * the account. Rejects mismatched membership without leaking peer state.
 */
@Service
public class QueueHeartbeatService {
    private final SessionValidationPort sessions;
    private final QueueMembershipPort memberships;
    private final PresencePort presence;
    private final Clock clock;

    public QueueHeartbeatService(
            SessionValidationPort sessions,
            QueueMembershipPort memberships,
            PresencePort presence,
            Clock clock) {
        this.sessions = Objects.requireNonNull(sessions, "sessions");
        this.memberships = Objects.requireNonNull(memberships, "memberships");
        this.presence = Objects.requireNonNull(presence, "presence");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public record HeartbeatCommand(UUID expectedMembershipId) {
        public HeartbeatCommand {
            Objects.requireNonNull(expectedMembershipId, "expectedMembershipId");
        }
    }

    public record HeartbeatResult(boolean refreshed, Instant heartbeatAt) {}

    /**
     * Heartbeat for the authenticated actor. Requires an active session and membership match.
     *
     * @throws AuthenticationFailureException when the actor is unauthenticated
     * @throws ObjectForbiddenException when session is inactive or membership does not match
     */
    public HeartbeatResult heartbeat(HeartbeatCommand command, ActorContext actor) {
        if (command == null || actor == null || actor.correlationId() == null) {
            throw new IllegalArgumentException("Heartbeat command and actor context are required");
        }
        if (actor.accountId().isEmpty()) {
            throw new AuthenticationFailureException();
        }
        UUID accountId = actor.accountId().orElseThrow();

        Optional<UUID> sessionId = sessions.activeSessionId(accountId);
        if (sessionId.isEmpty()) {
            throw new ObjectForbiddenException();
        }

        Instant now = clock.instant();
        boolean membershipRefreshed =
                memberships.refreshTtl(accountId, command.expectedMembershipId(), now);
        if (!membershipRefreshed) {
            throw new ObjectForbiddenException();
        }

        boolean presenceRefreshed = presence.refreshPresence(accountId, sessionId.get(), now);
        if (!presenceRefreshed) {
            throw new ObjectForbiddenException();
        }

        return new HeartbeatResult(true, now);
    }
}
