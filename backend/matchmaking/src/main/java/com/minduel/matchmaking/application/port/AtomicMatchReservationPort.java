package com.minduel.matchmaking.application.port;

/**
 * Executes the atomic Redis reservation script (KB §11.6). Implementations wrap
 * {@code atomic_reserve.lua}.
 */
public interface AtomicMatchReservationPort {
    AtomicReservationResult reserve(AtomicReservationCommand command);
}
