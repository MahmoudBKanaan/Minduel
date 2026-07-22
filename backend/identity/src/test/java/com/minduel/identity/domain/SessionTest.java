package com.minduel.identity.domain;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SessionTest {

    private static final Instant T0 = Instant.parse("2026-07-19T12:00:00Z");

    @Test
    void issueBindsAccountDeviceFamilyAndExpiry() {
        UUID accountId = UUID.randomUUID();
        UUID deviceId = UUID.randomUUID();
        UUID familyId = UUID.randomUUID();
        byte[] hash = new byte[] {1, 2, 3};

        Session session =
                Session.issue(
                        UUID.randomUUID(),
                        accountId,
                        deviceId,
                        familyId,
                        hash,
                        T0,
                        T0.plusSeconds(3600));

        assertTrue(session.isBoundToAccount(accountId));
        assertTrue(session.isBoundToDevice(deviceId));
        assertTrue(session.belongsToFamily(familyId));
        assertTrue(session.isActive(T0.plusSeconds(10)));
        assertFalse(session.isExpired(T0.plusSeconds(10)));
        assertTrue(session.isExpired(T0.plusSeconds(3600)));
        assertArrayEquals(hash, session.refreshTokenHash());
    }

    @Test
    void rotationUpdatesHashKeepsFamilyAndStoresPrevious() {
        byte[] current = new byte[] {9, 9, 9};
        byte[] next = new byte[] {8, 8, 8};
        Session session =
                Session.issue(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        current,
                        T0,
                        T0.plusSeconds(3600));

        Instant rotatedAt = T0.plusSeconds(60);
        Session rotated = session.rotate(current, next, rotatedAt, rotatedAt.plusSeconds(3600));

        assertTrue(rotated.belongsToFamily(session.tokenFamilyId()));
        assertTrue(rotated.matchesCurrentRefreshHash(next));
        assertTrue(rotated.matchesPreviousRefreshHash(current));
        assertTrue(rotated.rotatedAt().isPresent());
        assertTrue(session.indicatesRefreshReuse(current) == false);
        assertTrue(rotated.indicatesRefreshReuse(current));
        assertFalse(rotated.indicatesRefreshReuse(next));
    }

    @Test
    void revocationAndReuseDetection() {
        Session session =
                Session.issue(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        new byte[] {1},
                        T0,
                        T0.plusSeconds(100));

        Session revoked = session.revoke(T0.plusSeconds(5));
        assertTrue(revoked.isRevoked());
        assertFalse(revoked.isActive(T0.plusSeconds(6)));

        Session rotated =
                session.rotate(new byte[] {1}, new byte[] {2}, T0.plusSeconds(1), T0.plusSeconds(100));
        Session reused = rotated.markReuseDetected(T0.plusSeconds(2));
        assertTrue(reused.isReuseDetected());
        assertTrue(reused.isRevoked() || reused.revokedAt().isPresent());
        assertFalse(reused.isActive(T0.plusSeconds(3)));
    }

    @Test
    void rotateRejectsMismatchAndInactive() {
        Session session =
                Session.issue(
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
    }

    @Test
    void emptyRefreshHashRejected() {
        assertThrows(
                IllegalArgumentException.class,
                () -> Session.issue(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        new byte[0],
                        T0,
                        T0.plusSeconds(1)));
    }
}
