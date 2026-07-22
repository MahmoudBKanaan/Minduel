package com.minduel.identity.application;

import com.minduel.identity.application.port.PresenceInvalidationPort;
import com.minduel.identity.domain.Session;
import com.minduel.identity.domain.SessionRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Revokes the current session and invalidates its Redis/WebSocket presence for the authenticated
 * account.
 */
@Service
public class LogoutUseCase {
    private final SessionRepository sessions;
    private final PresenceInvalidationPort presence;
    private final Clock clock;

    public LogoutUseCase(SessionRepository sessions, PresenceInvalidationPort presence, Clock clock) {
        this.sessions = Objects.requireNonNull(sessions);
        this.presence = Objects.requireNonNull(presence);
        this.clock = Objects.requireNonNull(clock);
    }

    public LogoutResult logout(LogoutCommand command, ActorContext actorContext) {
        if (command == null || actorContext == null || actorContext.correlationId() == null) {
            throw new IllegalArgumentException("Logout command and actor context are required");
        }
        if (actorContext.accountId().isEmpty()) {
            throw new AuthenticationFailureException();
        }
        return logoutValidated(command, actorContext);
    }

    @Transactional
    public LogoutResult logoutValidated(LogoutCommand command, ActorContext actorContext) {
        UUID accountId = actorContext.accountId().orElseThrow(AuthenticationFailureException::new);
        Instant now = clock.instant();

        Session session = sessions.findById(command.sessionId()).orElse(null);
        if (session == null) {
            // Idempotent: already gone.
            presence.invalidateSessionPresence(accountId, command.sessionId());
            return new LogoutResult(true);
        }
        if (!session.isBoundToAccount(accountId)) {
            // Do not reveal cross-account session existence.
            throw new ObjectForbiddenException();
        }

        if (!session.isRevoked()) {
            sessions.revoke(session.id(), now);
        }
        presence.invalidateSessionPresence(accountId, session.id());
        return new LogoutResult(true);
    }
}
