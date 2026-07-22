package com.minduel.identity.application;

import com.minduel.identity.application.port.LiveEligibilityRevocationPort;
import com.minduel.identity.application.port.PresenceInvalidationPort;
import com.minduel.identity.domain.Account;
import com.minduel.identity.domain.AccountStatus;
import com.minduel.identity.domain.Session;
import com.minduel.identity.domain.SessionRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * When an account becomes suspended, banned, deletion-pending or deleted, revokes all sessions and
 * clears active queue/media eligibility (KB safety / identity lifecycle).
 */
@Component
public class AccountRestrictionListener {
    public static final Set<AccountStatus> RESTRICTING_STATUSES = EnumSet.of(
            AccountStatus.SUSPENDED,
            AccountStatus.BANNED,
            AccountStatus.DELETION_PENDING,
            AccountStatus.DELETED);

    private final SessionRepository sessions;
    private final LiveEligibilityRevocationPort liveEligibility;
    private final PresenceInvalidationPort presence;
    private final Clock clock;

    public AccountRestrictionListener(
            SessionRepository sessions,
            LiveEligibilityRevocationPort liveEligibility,
            PresenceInvalidationPort presence,
            Clock clock) {
        this.sessions = Objects.requireNonNull(sessions, "sessions");
        this.liveEligibility = Objects.requireNonNull(liveEligibility, "liveEligibility");
        this.presence = Objects.requireNonNull(presence, "presence");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /**
     * Invoked after a successful account status change. No-op when the new status is not
     * restricting (e.g. ACTIVE, RESTRICTED).
     */
    @Transactional
    public RestrictionResult onAccountStatusChanged(Account previous, Account updated) {
        Objects.requireNonNull(updated, "updated");
        if (!RESTRICTING_STATUSES.contains(updated.status())) {
            return RestrictionResult.notApplicable(updated.id(), updated.status());
        }
        if (previous != null
                && previous.status() == updated.status()
                && RESTRICTING_STATUSES.contains(previous.status())) {
            // Already in a restricting state — still ensure sessions are revoked (idempotent).
        }
        return applyRestriction(updated.id());
    }

    /** Direct application when only the account id and restricting status are known. */
    @Transactional
    public RestrictionResult applyRestriction(UUID accountId) {
        Objects.requireNonNull(accountId, "accountId");
        Instant now = clock.instant();

        List<Session> active = sessions.findActiveByAccount(accountId, now);
        int revoked = sessions.revokeAllForAccount(accountId, now);
        for (Session session : active) {
            presence.invalidateSessionPresence(accountId, session.id());
        }
        liveEligibility.revokeQueueAndMediaEligibility(accountId);

        return new RestrictionResult(accountId, true, revoked, active.size());
    }

    public static boolean isRestricting(AccountStatus status) {
        return status != null && RESTRICTING_STATUSES.contains(status);
    }

    public record RestrictionResult(
            UUID accountId, boolean applied, int sessionsRevoked, int presenceInvalidations) {
        public static RestrictionResult notApplicable(UUID accountId, AccountStatus status) {
            return new RestrictionResult(accountId, false, 0, 0);
        }
    }
}
