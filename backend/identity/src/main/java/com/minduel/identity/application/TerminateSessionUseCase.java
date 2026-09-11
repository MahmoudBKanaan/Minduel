package com.minduel.identity.application;

import com.minduel.identity.application.port.PresenceInvalidationPort;
import com.minduel.identity.domain.Session;
import com.minduel.identity.domain.SessionRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Terminates another device session when the caller owns it and has recent authentication. Does not
 * reveal whether a session belongs to another account.
 */
@Service
public class TerminateSessionUseCase {
    public static final Duration DEFAULT_RECENT_AUTH_WINDOW = Duration.ofMinutes(15);

    private final SessionRepository sessions;
    private final PresenceInvalidationPort presence;
    private final Clock clock;
    private final RecentAuthenticationGate recentAuth;
    private final Duration recentAuthWindow;

    @org.springframework.beans.factory.annotation.Autowired
    public TerminateSessionUseCase(
            SessionRepository sessions,
            PresenceInvalidationPort presence,
            Clock clock,
            RecentAuthenticationGate recentAuth) {
        this(sessions, presence, clock, recentAuth, DEFAULT_RECENT_AUTH_WINDOW);
    }

    public TerminateSessionUseCase(
            SessionRepository sessions,
            PresenceInvalidationPort presence,
            Clock clock,
            RecentAuthenticationGate recentAuth,
            Duration recentAuthWindow) {
        this.sessions = Objects.requireNonNull(sessions);
        this.presence = Objects.requireNonNull(presence);
        this.clock = Objects.requireNonNull(clock);
        this.recentAuth = Objects.requireNonNull(recentAuth);
        this.recentAuthWindow = Objects.requireNonNull(recentAuthWindow);
    }

    public DeleteSessionResult terminate(DeleteSessionCommand command, ActorContext actorContext) {
        if (command == null || actorContext == null || actorContext.correlationId() == null) {
            throw new IllegalArgumentException("Delete-session command and actor context are required");
        }
        if (actorContext.accountId().isEmpty()) {
            throw new AuthenticationFailureException();
        }
        return terminateOwned(command, actorContext);
    }

    @Transactional
    public DeleteSessionResult terminateOwned(DeleteSessionCommand command, ActorContext actorContext) {
        UUID accountId = actorContext.accountId().orElseThrow(AuthenticationFailureException::new);
        Instant now = clock.instant();

        if (!recentAuth.hasRecentAuthentication(actorContext, now, recentAuthWindow)) {
            throw new ObjectForbiddenException();
        }

        Optional<Session> found = sessions.findById(command.sessionId());
        if (found.isEmpty()) {
            // Idempotent success without leaking existence.
            return new DeleteSessionResult(true);
        }
        Session target = found.get();
        if (!target.isBoundToAccount(accountId)) {
            throw new ObjectForbiddenException();
        }

        if (!target.isRevoked()) {
            sessions.revoke(target.id(), now);
        }
        presence.invalidateSessionPresence(accountId, target.id());
        return new DeleteSessionResult(true);
    }

    @FunctionalInterface
    public interface RecentAuthenticationGate {
        boolean hasRecentAuthentication(ActorContext actor, Instant now, Duration window);
    }
}
