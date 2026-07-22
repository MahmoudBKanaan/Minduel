package com.minduel.identity.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AccountTest {

    private static final Instant T0 = Instant.parse("2026-07-19T10:00:00Z");
    private static final Instant T1 = Instant.parse("2026-07-19T11:00:00Z");

    @Test
    void activeTransitionsToRestrictedSuspendedBannedAndDeletionPending() {
        Account account = Account.active(UUID.randomUUID(), T0);
        assertEquals(AccountStatus.ACTIVE, account.status());

        Account restricted = account.restrict(T1);
        assertEquals(AccountStatus.RESTRICTED, restricted.status());
        assertEquals(1, restricted.version());

        Account suspended = account.suspend(T1);
        assertEquals(AccountStatus.SUSPENDED, suspended.status());

        Account banned = account.ban(T1);
        assertEquals(AccountStatus.BANNED, banned.status());

        Account pending = account.requestDeletion(T1);
        assertEquals(AccountStatus.DELETION_PENDING, pending.status());
        assertTrue(pending.deletionRequestedAt().isPresent());
    }

    @Test
    void deletionPendingCompletesToDeleted() {
        Account pending = Account.active(UUID.randomUUID(), T0).requestDeletion(T1);
        Account deleted = pending.completeDeletion(T1.plusSeconds(60));
        assertEquals(AccountStatus.DELETED, deleted.status());
        assertTrue(deleted.deletedAt().isPresent());
        assertTrue(deleted.isDeleted());
    }

    @Test
    void deletedCannotBeReactivated() {
        Account deleted =
                Account.active(UUID.randomUUID(), T0)
                        .requestDeletion(T1)
                        .completeDeletion(T1.plusSeconds(1));

        assertFalse(deleted.canTransitionTo(AccountStatus.ACTIVE));
        assertThrows(IllegalStateException.class, () -> deleted.reactivate(T1.plusSeconds(120)));
        assertThrows(
                IllegalStateException.class, () -> deleted.transitionTo(AccountStatus.RESTRICTED, T1));
        for (AccountStatus target : AccountStatus.values()) {
            assertFalse(deleted.canTransitionTo(target));
        }
    }

    @Test
    void illegalTransitionsAreRejected() {
        Account banned = Account.active(UUID.randomUUID(), T0).ban(T1);
        assertThrows(IllegalStateException.class, () -> banned.reactivate(T1.plusSeconds(1)));
        assertTrue(banned.canTransitionTo(AccountStatus.DELETION_PENDING));
    }

    @Test
    void statusHelperSemantics() {
        assertTrue(AccountStatus.ACTIVE.allowsLiveInteraction());
        assertTrue(AccountStatus.RESTRICTED.allowsLiveInteraction());
        assertFalse(AccountStatus.SUSPENDED.allowsLiveInteraction());
        assertTrue(AccountStatus.BANNED.isModerationBlock());
        assertTrue(AccountStatus.DELETED.isTerminal());
    }
}
