package com.minduel.battle.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

final class BattleStateTest {

    @Test
    void definesAllKnowledgeBaseLifecycleStates() {
        Set<BattleState> expected = EnumSet.of(
                BattleState.RESERVED,
                BattleState.CONNECTING_CONTROL,
                BattleState.CONNECTING_MEDIA,
                BattleState.NEGOTIATING_COMPETITION,
                BattleState.PREPARING_ROUNDS,
                BattleState.ACTIVE,
                BattleState.RECOVERING,
                BattleState.FINALISING,
                BattleState.COMPLETED,
                BattleState.TERMINATED);
        assertEquals(expected, EnumSet.allOf(BattleState.class));
        assertEquals(10, BattleState.values().length);
    }

    @Test
    void terminalStatesCannotAdvance() {
        assertTrue(BattleState.COMPLETED.isTerminal());
        assertTrue(BattleState.TERMINATED.isTerminal());
        assertFalse(BattleState.ACTIVE.isTerminal());
        assertFalse(BattleState.COMPLETED.canTransitionTo(BattleState.ACTIVE));
        assertFalse(BattleState.TERMINATED.canTransitionTo(BattleState.RECOVERING));
    }

    @Test
    void happyPathTransitions() {
        assertTrue(BattleState.RESERVED.canTransitionTo(BattleState.CONNECTING_CONTROL));
        assertTrue(BattleState.CONNECTING_CONTROL.canTransitionTo(BattleState.CONNECTING_MEDIA));
        assertTrue(BattleState.CONNECTING_MEDIA.canTransitionTo(BattleState.NEGOTIATING_COMPETITION));
        assertTrue(BattleState.NEGOTIATING_COMPETITION.canTransitionTo(BattleState.PREPARING_ROUNDS));
        assertTrue(BattleState.PREPARING_ROUNDS.canTransitionTo(BattleState.ACTIVE));
        assertTrue(BattleState.ACTIVE.canTransitionTo(BattleState.FINALISING));
        assertTrue(BattleState.FINALISING.canTransitionTo(BattleState.COMPLETED));
    }

    @Test
    void recoveryAndTerminationAreAllowedFromLiveStates() {
        assertTrue(BattleState.ACTIVE.canTransitionTo(BattleState.RECOVERING));
        assertTrue(BattleState.ACTIVE.canTransitionTo(BattleState.TERMINATED));
        assertTrue(BattleState.RECOVERING.canTransitionTo(BattleState.ACTIVE));
        assertTrue(BattleState.CONNECTING_MEDIA.canTransitionTo(BattleState.RECOVERING));
    }

    @Test
    void allowsRoundPlayOnlyWhenActiveOrRecovering() {
        assertTrue(BattleState.ACTIVE.allowsRoundPlay());
        assertTrue(BattleState.RECOVERING.allowsRoundPlay());
        assertFalse(BattleState.PREPARING_ROUNDS.allowsRoundPlay());
        assertFalse(BattleState.COMPLETED.allowsRoundPlay());
    }

    @Test
    void parseIsCaseInsensitive() {
        assertEquals(BattleState.NEGOTIATING_COMPETITION, BattleState.parse("negotiating_competition"));
        assertThrows(IllegalArgumentException.class, () -> BattleState.parse("LOBBY"));
    }
}
