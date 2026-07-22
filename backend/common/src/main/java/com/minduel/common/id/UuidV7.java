package com.minduel.common.id;

import java.security.SecureRandom;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

/**
 * UUID version 7 (RFC 9562) generation and strict canonical parsing for Minduel identifiers.
 *
 * <p>Generated ids are time-ordered (48-bit Unix epoch milliseconds) with a monotonic counter for
 * same-millisecond collisions. {@link #parse(String)} accepts only lowercase canonical string form
 * of a version-7 UUID.
 */
public final class UuidV7 {
    private static final SecureRandom RANDOM = new SecureRandom();
    /** Packs last timestamp millis in high 48 bits-worth and 12-bit sequence in low bits. */
    private static final AtomicLong LAST_TIMESTAMP_AND_SEQ = new AtomicLong();

    private static final long NIL_MSB = 0L;
    private static final long NIL_LSB = 0L;

    private UuidV7() {}

    /** Generates a new UUID version 7 using the current wall clock. */
    public static UUID newId() {
        return newId(System.currentTimeMillis());
    }

    /**
     * Generates a new UUID version 7 for the given Unix epoch milliseconds (primarily for tests).
     */
    public static UUID newId(long epochMillis) {
        if (epochMillis < 0) {
            throw new IllegalArgumentException("epochMillis must be non-negative");
        }
        long ts = epochMillis & 0xFFFF_FFFF_FFFFL;

        long packed;
        long prev;
        do {
            prev = LAST_TIMESTAMP_AND_SEQ.get();
            long prevTs = prev >>> 16;
            long prevSeq = prev & 0xFFFL;
            long seq;
            if (ts > prevTs) {
                seq = RANDOM.nextInt(1 << 12) & 0xFFFL;
            } else if (ts == prevTs) {
                seq = (prevSeq + 1) & 0xFFFL;
                if (seq == 0) {
                    // Sequence overflow within the millisecond — advance the timestamp.
                    ts = (ts + 1) & 0xFFFF_FFFF_FFFFL;
                    seq = RANDOM.nextInt(1 << 12) & 0xFFFL;
                }
            } else {
                // Clock moved backwards: keep monotonic ordering from previous timestamp.
                ts = prevTs;
                seq = (prevSeq + 1) & 0xFFFL;
                if (seq == 0) {
                    ts = (ts + 1) & 0xFFFF_FFFF_FFFFL;
                    seq = RANDOM.nextInt(1 << 12) & 0xFFFL;
                }
            }
            packed = (ts << 16) | seq;
        } while (!LAST_TIMESTAMP_AND_SEQ.compareAndSet(prev, packed));

        long seq = packed & 0xFFFL;
        long timestamp = packed >>> 16;

        // msb: 48-bit timestamp | ver(4)=0111 | rand_a(12)
        long msb = (timestamp << 16) | (0x7L << 12) | seq;

        // lsb: variant(2)=10 | 62-bit random
        long randomLsb = RANDOM.nextLong() & 0x3FFF_FFFF_FFFF_FFFFL;
        long lsb = (0x2L << 62) | randomLsb;

        return new UUID(msb, lsb);
    }

    /**
     * Parses a lowercase canonical UUID string and requires version 7.
     *
     * @throws IllegalArgumentException if malformed, non-canonical (e.g. uppercase), nil, or not v7
     */
    public static UUID parse(String value) {
        Objects.requireNonNull(value, "value");
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            throw new IllegalArgumentException("UUID must not be blank");
        }
        if (!isLowercaseCanonicalForm(trimmed)) {
            throw new IllegalArgumentException(
                    "UUID must be lowercase canonical form (8-4-4-4-12 hex)");
        }
        final UUID uuid;
        try {
            uuid = UUID.fromString(trimmed);
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("malformed UUID", ex);
        }
        if (!trimmed.equals(uuid.toString())) {
            throw new IllegalArgumentException("UUID must use lowercase canonical string form");
        }
        if (isNil(uuid)) {
            throw new IllegalArgumentException("nil UUID is not allowed");
        }
        if (uuid.version() != 7) {
            throw new IllegalArgumentException("UUID version must be 7, was " + uuid.version());
        }
        if (uuid.variant() != 2) {
            throw new IllegalArgumentException("UUID variant must be IETF RFC 4122/9562");
        }
        return uuid;
    }

    /** Returns {@code true} if {@code value} is a lowercase canonical UUID version 7 string. */
    public static boolean isCanonicalV7(String value) {
        if (value == null) {
            return false;
        }
        try {
            parse(value);
            return true;
        } catch (RuntimeException ex) {
            return false;
        }
    }

    /** Extracts the 48-bit Unix epoch milliseconds embedded in a UUID v7. */
    public static long timestampEpochMillis(UUID uuid) {
        Objects.requireNonNull(uuid, "uuid");
        if (uuid.version() != 7) {
            throw new IllegalArgumentException("UUID version must be 7");
        }
        return uuid.getMostSignificantBits() >>> 16;
    }

    public static boolean isNil(UUID uuid) {
        return uuid.getMostSignificantBits() == NIL_MSB && uuid.getLeastSignificantBits() == NIL_LSB;
    }

    private static boolean isLowercaseCanonicalForm(String value) {
        if (value.length() != 36) {
            return false;
        }
        for (int i = 0; i < 36; i++) {
            char c = value.charAt(i);
            if (i == 8 || i == 13 || i == 18 || i == 23) {
                if (c != '-') {
                    return false;
                }
            } else {
                boolean hex = (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f');
                if (!hex) {
                    return false;
                }
            }
        }
        return true;
    }
}
