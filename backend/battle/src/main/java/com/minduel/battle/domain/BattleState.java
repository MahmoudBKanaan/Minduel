package com.minduel.battle.domain;

import java.util.EnumSet;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * Authoritative battle lifecycle states (KB §14 / figure 2).
 *
 * <p>Server-owned; clients render projections of these states and never advance them unilaterally.
 */
public enum BattleState {
    /** Match lease held; participants have not yet fully entered battle control plane. */
    RESERVED,
    /** Establishing authenticated control / WebSocket session. */
    CONNECTING_CONTROL,
    /** Establishing media path (e.g. LiveKit grant + connect). */
    CONNECTING_MEDIA,
    /** Four-option competition negotiation / vote (random path) or fixed competition already chosen. */
    NEGOTIATING_COMPETITION,
    /** Ten-question set selected and materialised before round one. */
    PREPARING_ROUNDS,
    /** Rounds 1–10 in progress under server authority. */
    ACTIVE,
    /** Temporary recovery after disconnect / media loss while lease and sequence remain authoritative. */
    RECOVERING,
    /** Last round complete; computing result, strikes disclosure preparation, experience. */
    FINALISING,
    /** Terminal success path: result and experience settled. */
    COMPLETED,
    /** Terminal abnormal path: leave, safety, double-DQ, cancel, unrecoverable failure. */
    TERMINATED;

    private static final Set<BattleState> TERMINAL = EnumSet.of(COMPLETED, TERMINATED);

    public boolean isTerminal() {
        return TERMINAL.contains(this);
    }

    public boolean isPreActive() {
        return ordinal() < ACTIVE.ordinal();
    }

    public boolean allowsRoundPlay() {
        return this == ACTIVE || this == RECOVERING;
    }

    /**
     * Conservative allowed transitions for the core happy path and recovery. Unknown or illegal
     * transitions return false (server must reject).
     */
    public boolean canTransitionTo(BattleState next) {
        Objects.requireNonNull(next, "next");
        if (this == next) {
            return true;
        }
        if (isTerminal()) {
            return false;
        }
        return switch (this) {
            case RESERVED ->
                    next == CONNECTING_CONTROL || next == RECOVERING || next == TERMINATED;
            case CONNECTING_CONTROL ->
                    next == CONNECTING_MEDIA || next == RECOVERING || next == TERMINATED;
            case CONNECTING_MEDIA ->
                    next == NEGOTIATING_COMPETITION
                            || next == PREPARING_ROUNDS
                            || next == RECOVERING
                            || next == TERMINATED;
            case NEGOTIATING_COMPETITION ->
                    next == PREPARING_ROUNDS || next == RECOVERING || next == TERMINATED;
            case PREPARING_ROUNDS -> next == ACTIVE || next == RECOVERING || next == TERMINATED;
            case ACTIVE -> next == RECOVERING || next == FINALISING || next == TERMINATED;
            case RECOVERING ->
                    next == CONNECTING_CONTROL
                            || next == CONNECTING_MEDIA
                            || next == NEGOTIATING_COMPETITION
                            || next == PREPARING_ROUNDS
                            || next == ACTIVE
                            || next == FINALISING
                            || next == TERMINATED;
            case FINALISING -> next == COMPLETED || next == TERMINATED;
            case COMPLETED, TERMINATED -> false;
        };
    }

    public static BattleState parse(String raw) {
        Objects.requireNonNull(raw, "state");
        return BattleState.valueOf(raw.strip().toUpperCase(Locale.ROOT));
    }
}
