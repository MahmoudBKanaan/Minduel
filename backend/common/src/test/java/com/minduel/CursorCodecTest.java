package com.minduel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.common.pagination.CursorCodec;
import com.minduel.common.pagination.CursorCodec.CursorException;
import com.minduel.common.pagination.CursorCodec.CursorPayload;
import com.minduel.common.time.FixedTimeProvider;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CursorCodecTest {

    private byte[] key;
    private FixedTimeProvider clock;
    private CursorCodec codec;
    private String filterHash;

    @BeforeEach
    void setUp() {
        key = new byte[32];
        for (int i = 0; i < key.length; i++) {
            key[i] = (byte) (i + 9);
        }
        clock = FixedTimeProvider.at(Instant.parse("2026-07-19T22:00:00Z"));
        codec = new CursorCodec(key, clock, Duration.ofMinutes(30));
        filterHash = CursorCodec.filterHash("language=en&state=active");
    }

    @Test
    void tamperIsRejected() {
        String cursor = codec.encode("sort|2026-07-19T21:00:00Z|id", "asc", filterHash);
        char[] chars = cursor.toCharArray();
        int idx = cursor.lastIndexOf('.') + 2;
        chars[idx] = chars[idx] == 'A' ? 'B' : 'A';
        String tampered = new String(chars);
        CursorException ex =
                assertThrows(CursorException.class, () -> codec.decode(tampered, filterHash));
        assertTrue(ex.getMessage().toLowerCase().contains("tamper")
                || ex.getMessage().toLowerCase().contains("signature"));
    }

    @Test
    void filterMismatchIsRejected() {
        String cursor = codec.encode("key-1", "desc", filterHash);
        String other = CursorCodec.filterHash("language=ar&state=active");
        CursorException ex =
                assertThrows(CursorException.class, () -> codec.decode(cursor, other));
        assertTrue(ex.getMessage().toLowerCase().contains("filter"));
        // Matching filter succeeds.
        CursorPayload payload = codec.decode(cursor, filterHash);
        assertEquals("key-1", payload.sortKey());
        assertEquals("desc", payload.normalizedDirection());
        assertEquals(filterHash, payload.filterHash());
    }

    @Test
    void expiryIsEnforced() {
        Instant expires = clock.now().plusSeconds(60);
        String cursor = codec.encode(new CursorPayload("k", "asc", filterHash, expires));
        clock.set(expires.plusSeconds(1));
        CursorException ex =
                assertThrows(CursorException.class, () -> codec.decode(cursor, filterHash));
        assertTrue(ex.getMessage().toLowerCase().contains("expired"));
    }

    @Test
    void stableOrderingAcrossEncodeDecodeAndPageWalk() {
        List<String> sortKeys = List.of(
                "2026-07-01T00:00:00Z|aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa",
                "2026-07-02T00:00:00Z|bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb",
                "2026-07-03T00:00:00Z|cccccccc-cccc-4ccc-8ccc-cccccccccccc");
        List<String> cursors = new ArrayList<>();
        for (String sortKey : sortKeys) {
            cursors.add(codec.encode(sortKey, "asc", filterHash));
        }
        // Same inputs → same cursor (stable).
        assertEquals(cursors.get(0), codec.encode(sortKeys.get(0), "asc", filterHash));

        List<String> decodedKeys = new ArrayList<>();
        for (String cursor : cursors) {
            decodedKeys.add(codec.decode(cursor, filterHash).sortKey());
        }
        assertEquals(sortKeys, decodedKeys);

        List<String> ordered = new ArrayList<>(decodedKeys);
        ordered.sort(Comparator.naturalOrder());
        assertEquals(sortKeys, ordered);

        assertNotEquals(
                codec.encode(sortKeys.get(0), "asc", filterHash),
                codec.encode(sortKeys.get(0), "desc", filterHash));
    }
}
