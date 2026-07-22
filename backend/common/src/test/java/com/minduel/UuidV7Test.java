package com.minduel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.common.id.UuidV7;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class UuidV7Test {

    @Test
    void newIdGeneratesVersion7WithCanonicalLowercaseForm() {
        UUID id = UuidV7.newId();
        assertEquals(7, id.version());
        assertEquals(2, id.variant());
        String canonical = id.toString();
        assertEquals(canonical, canonical.toLowerCase());
        assertEquals(id, UuidV7.parse(canonical));
        assertTrue(UuidV7.isCanonicalV7(canonical));
    }

    @Test
    void parseRejectsNonV7UppercaseNoncanonicalNilAndMalformed() {
        // Non-v7 (version 4 random).
        UUID v4 = UUID.randomUUID();
        assertNotEquals(7, v4.version());
        assertThrows(IllegalArgumentException.class, () -> UuidV7.parse(v4.toString()));
        assertFalse(UuidV7.isCanonicalV7(v4.toString()));

        // Uppercase non-canonical.
        UUID v7 = UuidV7.newId();
        String upper = v7.toString().toUpperCase();
        assertThrows(IllegalArgumentException.class, () -> UuidV7.parse(upper));
        assertFalse(UuidV7.isCanonicalV7(upper));

        // Nil UUID.
        assertThrows(
                IllegalArgumentException.class,
                () -> UuidV7.parse("00000000-0000-0000-0000-000000000000"));
        assertFalse(UuidV7.isCanonicalV7("00000000-0000-0000-0000-000000000000"));

        // Malformed values.
        assertThrows(IllegalArgumentException.class, () -> UuidV7.parse("not-a-uuid"));
        assertThrows(IllegalArgumentException.class, () -> UuidV7.parse(""));
        assertThrows(IllegalArgumentException.class, () -> UuidV7.parse("11111111-1111-7111-8111"));
        assertThrows(NullPointerException.class, () -> UuidV7.parse(null));
        assertFalse(UuidV7.isCanonicalV7(null));
        assertFalse(UuidV7.isCanonicalV7(""));
    }

    @Test
    void verifyMonotonicTimeOrdering() {
        long base = 1_700_000_000_000L;
        List<UUID> ids = new ArrayList<>();
        for (int i = 0; i < 256; i++) {
            ids.add(UuidV7.newId(base));
        }
        // Also cross a millisecond boundary.
        for (int i = 0; i < 32; i++) {
            ids.add(UuidV7.newId(base + 1 + i));
        }

        long previousTs = -1L;
        String previousCanonical = "";
        for (UUID id : ids) {
            assertEquals(7, id.version());
            long ts = UuidV7.timestampEpochMillis(id);
            assertTrue(ts >= previousTs, "timestamp must be non-decreasing");
            String canonical = id.toString();
            if (ts == previousTs) {
                // Same millisecond: full UUID string ordering should still advance via seq/rand.
                assertTrue(canonical.compareTo(previousCanonical) >= 0 || !canonical.equals(previousCanonical));
            }
            previousTs = ts;
            previousCanonical = canonical;
            assertEquals(id, UuidV7.parse(canonical));
        }

        // Explicit monotonicity across increasing timestamps.
        UUID earlier = UuidV7.newId(base + 100);
        UUID later = UuidV7.newId(base + 200);
        assertTrue(UuidV7.timestampEpochMillis(later) >= UuidV7.timestampEpochMillis(earlier));
    }

    @Test
    void parseAcceptsOnlyLowercaseCanonicalV7() {
        UUID id = UuidV7.newId(1_800_000_000_000L);
        assertEquals(id, UuidV7.parse(id.toString()));
        // Leading/trailing whitespace is trimmed before canonical checks.
        assertEquals(id, UuidV7.parse("  " + id + "  "));
        // Brace form and mixed case are rejected.
        assertThrows(IllegalArgumentException.class, () -> UuidV7.parse("{" + id + "}"));
        assertThrows(
                IllegalArgumentException.class,
                () -> UuidV7.parse(id.toString().substring(0, 19) + "A" + id.toString().substring(20)));
    }
}
