package com.minduel.safety.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.safety.domain.ModerationAction.Type;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("1374 ModerationAction")
final class ModerationActionTest {
    private static final Instant T0 = Instant.parse("2026-07-27T15:00:00Z");

    @Test
    void modelsInformationWarningRestrictionSuspensionAndPermanentBan() {
        assertEquals(
                Type.INFORMATION,
                action(Type.INFORMATION, null).typeEnum());
        assertEquals(Type.WARNING, action(Type.WARNING, null).typeEnum());
        assertEquals(
                Type.RESTRICTION,
                action(Type.RESTRICTION, T0.plusSeconds(86400)).typeEnum());
        assertEquals(
                Type.SUSPENSION,
                action(Type.SUSPENSION, T0.plusSeconds(604800)).typeEnum());
        assertEquals(Type.PERMANENT_BAN, action(Type.PERMANENT_BAN, null).typeEnum());

        assertTrue(Type.SUSPENSION.isSignificantSanction());
        assertTrue(Type.PERMANENT_BAN.isSignificantSanction());
        assertFalse(Type.WARNING.isSignificantSanction());
    }

    @Test
    void enforcesStartEndAndReason() {
        ModerationAction suspension = action(Type.SUSPENSION, T0.plusSeconds(100));
        assertTrue(suspension.isActiveAt(T0.plusSeconds(50)));
        assertFalse(suspension.isActiveAt(T0.plusSeconds(101)));

        assertThrows(
                IllegalArgumentException.class,
                () -> action(Type.SUSPENSION, null));
        assertThrows(
                IllegalArgumentException.class,
                () -> action(Type.PERMANENT_BAN, T0.plusSeconds(1)));
        assertThrows(
                IllegalArgumentException.class,
                () -> new ModerationAction(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        "BAN",
                        "HARASSMENT",
                        T0,
                        null,
                        UUID.randomUUID(),
                        T0));
        assertThrows(
                IllegalArgumentException.class,
                () -> new ModerationAction(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        "WARNING",
                        " ",
                        T0,
                        null,
                        UUID.randomUUID(),
                        T0));
    }

    private static ModerationAction action(Type type, Instant endsAt) {
        return ModerationAction.issue(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                type,
                ReportReason.HARASSMENT.code(),
                T0,
                endsAt,
                UUID.randomUUID(),
                T0);
    }
}
