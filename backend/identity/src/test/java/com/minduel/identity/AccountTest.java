package com.minduel.identity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.identity.domain.Account;
import com.minduel.identity.domain.AccountStatus;
import java.time.Instant;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Covers all legal and illegal account status transitions (KB identity lifecycle). */
class AccountTest {

    private static final Instant T0 = Instant.parse("2026-07-20T02:00:00Z");
    private static final Instant T1 = Instant.parse("2026-07-20T03:00:00Z");

    @Test
    void coversAllLegalTransitionsFromEachStatus() {
        for (AccountStatus from : AccountStatus.values()) {
            Account start = accountIn(from);
            for (AccountStatus to : from.allowedTransitions()) {
                Account next = start.transitionTo(to, T1);
                assertEquals(to, next.status());
                assertTrue(next.version() > start.version());
            }
        }
    }

    @Test
    void coversAllIllegalTransitions() {
        for (AccountStatus from : AccountStatus.values()) {
            Account start = accountIn(from);
            Set<AccountStatus> legal = from.allowedTransitions();
            for (AccountStatus to : AccountStatus.values()) {
                if (legal.contains(to)) {
                    continue;
                }
                assertFalse(start.canTransitionTo(to), from + " → " + to + " should be illegal");
                assertThrows(
                        IllegalStateException.class,
                        () -> start.transitionTo(to, T1),
                        from + " → " + to);
            }
        }
    }

    @Test
    void deletedProhibitsAnyReactivation() {
        Account deleted = Account.active(UUID.randomUUID(), T0)
                .requestDeletion(T1)
                .completeDeletion(T1.plusSeconds(1));
        assertTrue(deleted.isDeleted());
        assertTrue(AccountStatus.DELETED.allowedTransitions().isEmpty());
        for (AccountStatus target : AccountStatus.values()) {
            assertFalse(deleted.canTransitionTo(target));
            assertThrows(IllegalStateException.class, () -> deleted.transitionTo(target, T1.plusSeconds(10)));
        }
    }

    @Test
    void activePathHelpersMatchTransitionMatrix() {
        Account a = Account.active(UUID.randomUUID(), T0);
        assertEquals(AccountStatus.RESTRICTED, a.restrict(T1).status());
        assertEquals(AccountStatus.SUSPENDED, a.suspend(T1).status());
        assertEquals(AccountStatus.BANNED, a.ban(T1).status());
        assertEquals(AccountStatus.DELETION_PENDING, a.requestDeletion(T1).status());
        assertEquals(
                AccountStatus.DELETED,
                a.requestDeletion(T1).completeDeletion(T1.plusSeconds(1)).status());
        assertEquals(AccountStatus.ACTIVE, a.suspend(T1).reactivate(T1.plusSeconds(1)).status());
    }

    @Test
    void legalMatrixIsExactlyDocumented() {
        assertEquals(
                EnumSet.of(
                        AccountStatus.RESTRICTED,
                        AccountStatus.SUSPENDED,
                        AccountStatus.BANNED,
                        AccountStatus.DELETION_PENDING),
                AccountStatus.ACTIVE.allowedTransitions());
        assertEquals(
                EnumSet.of(
                        AccountStatus.ACTIVE,
                        AccountStatus.SUSPENDED,
                        AccountStatus.BANNED,
                        AccountStatus.DELETION_PENDING),
                AccountStatus.RESTRICTED.allowedTransitions());
        assertEquals(
                EnumSet.of(
                        AccountStatus.ACTIVE,
                        AccountStatus.RESTRICTED,
                        AccountStatus.BANNED,
                        AccountStatus.DELETION_PENDING),
                AccountStatus.SUSPENDED.allowedTransitions());
        assertEquals(EnumSet.of(AccountStatus.DELETION_PENDING), AccountStatus.BANNED.allowedTransitions());
        assertEquals(
                EnumSet.of(AccountStatus.DELETED, AccountStatus.ACTIVE, AccountStatus.RESTRICTED),
                AccountStatus.DELETION_PENDING.allowedTransitions());
        assertTrue(AccountStatus.DELETED.allowedTransitions().isEmpty());
    }

    private static Account accountIn(AccountStatus status) {
        Account active = Account.active(UUID.randomUUID(), T0);
        return switch (status) {
            case ACTIVE -> active;
            case RESTRICTED -> active.restrict(T1);
            case SUSPENDED -> active.suspend(T1);
            case BANNED -> active.ban(T1);
            case DELETION_PENDING -> active.requestDeletion(T1);
            case DELETED -> active.requestDeletion(T1).completeDeletion(T1.plusSeconds(1));
        };
    }
}
