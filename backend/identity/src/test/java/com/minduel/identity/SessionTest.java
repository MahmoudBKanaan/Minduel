package com.minduel.identity;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.identity.domain.Session;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Covers session rotation, expiry, revocation and refresh-token reuse (KB session security). */
class SessionTest {

    private static final Instant T0 = Instant.parse("2026-07-20T04:00:00Z");

    @Test
    void rotationKeepsFamilyStoresPreviousAndAdvancesHash() {
        byte[] current = new byte[] {1, 2, 3};
        byte[] next = new byte[] {4, 5, 6};
        UUID family = UUID.randomUUID();
        Session session = Session.issue(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                family,
                current,
                T0,
                T0.plusSeconds(3600));

        Instant rotatedAt = T0.plusSeconds(30);
        Session rotated = session.rotate(current, next, rotatedAt, rotatedAt.plusSeconds(3600));

        assertTrue(rotated.belongsToFamily(family));
        assertTrue(rotated.matchesCurrentRefreshHash(next));
        assertTrue(rotated.matchesPreviousRefreshHash(current));
        assertArrayEquals(current, rotated.previousHash().orElseThrow());
        assertTrue(rotated.rotatedAt().isPresent());
        assertTrue(rotated.isActive(rotatedAt.plusSeconds(1)));
    }

    @Test
    void expiryAndActiveChecks() {
        Session session = Session.issue(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                new byte[] {9},
                T0,
                T0.plusSeconds(100));
        assertTrue(session.isActive(T0.plusSeconds(50)));
        assertFalse(session.isExpired(T0.plusSeconds(50)));
        assertTrue(session.isExpired(T0.plusSeconds(100)));
        assertFalse(session.isActive(T0.plusSeconds(100)));
    }

    @Test
    void revocationEndsActivity() {
        Session session = Session.issue(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                new byte[] {1},
                T0,
                T0.plusSeconds(500));
        Session revoked = session.revoke(T0.plusSeconds(10));
        assertTrue(revoked.isRevoked());
        assertFalse(revoked.isActive(T0.plusSeconds(11)));
        // Idempotent revoke
        assertTrue(revoked.revoke(T0.plusSeconds(20)).isRevoked());
    }

    @Test
    void reuseDetectionOnPreviousHash() {
        byte[] first = new byte[] {10};
        byte[] second = new byte[] {20};
        Session session = Session.issue(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                first,
                T0,
                T0.plusSeconds(500));
        Session rotated = session.rotate(first, second, T0.plusSeconds(5), T0.plusSeconds(500));

        assertFalse(rotated.indicatesRefreshReuse(second));
        assertTrue(rotated.indicatesRefreshReuse(first));

        Session reused = rotated.markReuseDetected(T0.plusSeconds(6));
        assertTrue(reused.isReuseDetected());
        assertFalse(reused.isActive(T0.plusSeconds(7)));
        assertTrue(reused.revokedAt().isPresent());
    }

    @Test
    void rotateRejectsHashMismatchInactiveAndBadExpiry() {
        Session session = Session.issue(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                new byte[] {1},
                T0,
                T0.plusSeconds(100));
        assertThrows(
                IllegalStateException.class,
                () -> session.rotate(new byte[] {9}, new byte[] {2}, T0.plusSeconds(1), T0.plusSeconds(100)));
        Session revoked = session.revoke(T0.plusSeconds(1));
        assertThrows(
                IllegalStateException.class,
                () -> revoked.rotate(new byte[] {1}, new byte[] {2}, T0.plusSeconds(2), T0.plusSeconds(100)));
        assertThrows(
                IllegalArgumentException.class,
                () -> session.rotate(new byte[] {1}, new byte[] {2}, T0.plusSeconds(1), T0.plusSeconds(1)));
    }

    @Test
    void deviceAndAccountBinding() {
        UUID account = UUID.randomUUID();
        UUID device = UUID.randomUUID();
        Session session = Session.issue(
                UUID.randomUUID(), account, device, UUID.randomUUID(), new byte[] {1}, T0, T0.plusSeconds(10));
        assertTrue(session.isBoundToAccount(account));
        assertTrue(session.isBoundToDevice(device));
        assertFalse(session.isBoundToDevice(UUID.randomUUID()));
    }
}
