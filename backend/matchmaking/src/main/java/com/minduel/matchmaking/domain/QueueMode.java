package com.minduel.matchmaking.domain;

import java.util.Locale;
import java.util.Objects;

/**
 * Matchmaking queue mode (KB §11.1 / FR-012 / FR-013).
 *
 * <ul>
 *   <li>{@link #RANDOM} — language-specific affinity matching (requires complete assessment)
 *   <li>{@link #COMPETITION} — exact language + competition version queue
 * </ul>
 */
public enum QueueMode {
    RANDOM,
    COMPETITION;

    public boolean requiresCompetitionVersion() {
        return this == COMPETITION;
    }

    public boolean requiresCompleteAssessment() {
        return this == RANDOM;
    }

    public static QueueMode parse(String raw) {
        Objects.requireNonNull(raw, "mode");
        return QueueMode.valueOf(raw.strip().toUpperCase(Locale.ROOT));
    }
}
