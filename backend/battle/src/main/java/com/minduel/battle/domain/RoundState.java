package com.minduel.battle.domain;

import java.util.EnumSet;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * Authoritative per-round protocol states (KB §14.1 / §14.3).
 *
 * <p>Order follows: present question → first answer → first score → second answer → second score →
 * lock → reveal → fairness → discussion → readiness → completed.
 */
public enum RoundState {
    /** Question and scoring guidance presented to both seats. */
    QUESTION_PRESENTED,
    /** First speaker answer turn in progress. */
    FIRST_ANSWER,
    /** Listener scoring first speaker (concealed). */
    FIRST_SCORE,
    /** Second speaker answer turn in progress. */
    SECOND_ANSWER,
    /** First speaker scoring second speaker (concealed). */
    SECOND_SCORE,
    /** Both peer scores locked server-side; not yet revealed. */
    SCORES_LOCKED,
    /** Received scores revealed simultaneously to both participants. */
    SCORES_REVEALED,
    /** Fair / Unfair fairness responses collection. */
    FAIRNESS,
    /** Unscored discussion window. */
    DISCUSSION,
    /** Next-round readiness collection. */
    READINESS,
    /** Round finished; next round may start or battle finalises after round 10. */
    COMPLETED;

    private static final Set<RoundState> TERMINAL = EnumSet.of(COMPLETED);

    public boolean isTerminal() {
        return TERMINAL.contains(this);
    }

    public boolean isAnswering() {
        return this == FIRST_ANSWER || this == SECOND_ANSWER;
    }

    public boolean isScoring() {
        return this == FIRST_SCORE || this == SECOND_SCORE;
    }

    public boolean scoresConcealed() {
        return this == FIRST_SCORE || this == SECOND_SCORE || this == SCORES_LOCKED;
    }

    /**
     * Linear happy-path transitions. Recovery re-entry to the same state is allowed ({@code this ==
     * next}).
     */
    public boolean canTransitionTo(RoundState next) {
        Objects.requireNonNull(next, "next");
        if (this == next) {
            return true;
        }
        if (isTerminal()) {
            return false;
        }
        return switch (this) {
            case QUESTION_PRESENTED -> next == FIRST_ANSWER;
            case FIRST_ANSWER -> next == FIRST_SCORE;
            case FIRST_SCORE -> next == SECOND_ANSWER;
            case SECOND_ANSWER -> next == SECOND_SCORE;
            case SECOND_SCORE -> next == SCORES_LOCKED;
            case SCORES_LOCKED -> next == SCORES_REVEALED;
            case SCORES_REVEALED -> next == FAIRNESS;
            case FAIRNESS -> next == DISCUSSION;
            case DISCUSSION -> next == READINESS;
            case READINESS -> next == COMPLETED;
            case COMPLETED -> false;
        };
    }

    public static RoundState parse(String raw) {
        Objects.requireNonNull(raw, "state");
        return RoundState.valueOf(raw.strip().toUpperCase(Locale.ROOT));
    }
}
