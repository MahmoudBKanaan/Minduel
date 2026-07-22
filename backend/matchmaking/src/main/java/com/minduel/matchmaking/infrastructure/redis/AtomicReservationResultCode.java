package com.minduel.matchmaking.infrastructure.redis;

import java.util.Locale;

/** Result codes produced by {@code atomic_reserve.lua} and mapped by {@link AtomicReservationScript}. */
public enum AtomicReservationResultCode {
    OK,
    RESERVATION_EXISTS,
    NOT_IN_QUEUE,
    PARTITION_MISMATCH,
    LIVE_CONTEXT_MISMATCH,
    ELIGIBILITY_FAILED,
    INVALID_ARGS,
    UNKNOWN;

    public static AtomicReservationResultCode fromReply(String reply) {
        if (reply == null || reply.isBlank()) {
            return UNKNOWN;
        }
        String normalized = reply.trim().toUpperCase(Locale.ROOT);
        // Redis may prefix with ERR
        if (normalized.startsWith("ERR ")) {
            normalized = normalized.substring(4).trim();
        }
        int space = normalized.indexOf(' ');
        if (space > 0) {
            normalized = normalized.substring(0, space);
        }
        try {
            return AtomicReservationResultCode.valueOf(normalized);
        } catch (IllegalArgumentException ex) {
            if ("OK".equals(normalized)) {
                return OK;
            }
            return UNKNOWN;
        }
    }
}
