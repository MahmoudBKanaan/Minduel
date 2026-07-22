package com.minduel.battle.application;

/**
 * Authoritative battle deadline kinds (KB §14.2).
 *
 * <p>Handled by {@link BattleTimeoutHandler}; scheduled by {@link BattleTimerScheduler}.
 */
public enum BattleTimeoutKind {
    /** Match acceptance lease (20s) — release reservation. */
    MATCH_ACCEPTANCE,
    /** Media/audio connection (15s before recovery UI). */
    MEDIA_CONNECTION,
    /** Answer turn (90s) — no-answer score 0. */
    ANSWER,
    /** Peer-score submission (30s + reminder). */
    SCORE,
    /** Fairness response (20s) — NoResponse, no strike. */
    FAIRNESS,
    /** Discussion soft/max (60s / 180s). */
    DISCUSSION,
    /** Next-round readiness (60s) — no strike (BR-046). */
    READINESS,
    /** Disconnect grace (60s) — recovery / unresponsive. */
    DISCONNECT
}
