package com.minduel.battle.application.media;

import java.time.Duration;

/** Fail-closed admission policy for the self-hosted media plane and KS-AUDIO. */
public record MediaAdmissionPolicy(
        boolean newGrantsEnabled,
        int maximumActiveRooms,
        int maximumParticipantsPerRoom,
        Duration maximumSessionDuration) {
    public static final int MINDUEL_PARTICIPANTS_PER_ROOM = 2;
    public static final Duration DEFAULT_MAXIMUM_SESSION_DURATION = Duration.ofMinutes(30);

    public MediaAdmissionPolicy {
        if (maximumActiveRooms < 1) {
            throw new IllegalArgumentException("maximumActiveRooms must be positive");
        }
        if (maximumParticipantsPerRoom != MINDUEL_PARTICIPANTS_PER_ROOM) {
            throw new IllegalArgumentException("Minduel media rooms must contain exactly two participants");
        }
        if (maximumSessionDuration == null
                || maximumSessionDuration.isZero()
                || maximumSessionDuration.isNegative()
                || maximumSessionDuration.compareTo(Duration.ofHours(2)) > 0) {
            throw new IllegalArgumentException("maximumSessionDuration must be positive and at most two hours");
        }
    }

    public static MediaAdmissionPolicy localDefaults() {
        return new MediaAdmissionPolicy(true, 10_000, MINDUEL_PARTICIPANTS_PER_ROOM, DEFAULT_MAXIMUM_SESSION_DURATION);
    }
}
