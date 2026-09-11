package com.minduel.battle.domain;

import java.util.Locale;
import java.util.Objects;

/**
 * Fixed two-person battle seat (KB §14.1 / battle_participant).
 *
 * <p>First speaker alternates each round: seat {@link #A} speaks first on odd rounds (1, 3, …), seat
 * {@link #B} on even rounds (2, 4, …).
 */
public enum ParticipantSeat {
    A,
    B;

    public ParticipantSeat opponent() {
        return this == A ? B : A;
    }

    /** True when this seat is the first speaker for {@code roundNumber} (1..10). */
    public boolean isFirstSpeaker(int roundNumber) {
        return this == firstSpeakerForRound(roundNumber);
    }

    /** True when this seat is the second speaker (listener first) for the round. */
    public boolean isSecondSpeaker(int roundNumber) {
        return this == firstSpeakerForRound(roundNumber).opponent();
    }

    /**
     * First speaker for a 1-based round index.
     *
     * @param roundNumber round in {@code 1..10}
     */
    public static ParticipantSeat firstSpeakerForRound(int roundNumber) {
        requireRound(roundNumber);
        // Odd rounds → A; even rounds → B.
        return (roundNumber % 2 != 0) ? A : B;
    }

    /** Second speaker / first listener for the round. */
    public static ParticipantSeat secondSpeakerForRound(int roundNumber) {
        return firstSpeakerForRound(roundNumber).opponent();
    }

    /** Whether {@code roundNumber} is odd (A leads). */
    public static boolean isOddRound(int roundNumber) {
        requireRound(roundNumber);
        return roundNumber % 2 != 0;
    }

    /** Whether {@code roundNumber} is even (B leads). */
    public static boolean isEvenRound(int roundNumber) {
        return !isOddRound(roundNumber);
    }

    public static ParticipantSeat parse(String raw) {
        Objects.requireNonNull(raw, "seat");
        return ParticipantSeat.valueOf(raw.strip().toUpperCase(Locale.ROOT));
    }

    private static void requireRound(int roundNumber) {
        if (roundNumber < 1 || roundNumber > 10) {
            throw new IllegalArgumentException("roundNumber must be between 1 and 10");
        }
    }
}
