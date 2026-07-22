package com.minduel.battle.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.domain.BattleCommand.AnswerCompleted;
import com.minduel.battle.domain.BattleCommand.AnswerStarted;
import com.minduel.battle.domain.BattleCommand.CastCompetitionVote;
import com.minduel.battle.domain.BattleCommand.ConnectControl;
import com.minduel.battle.domain.BattleCommand.ConnectMedia;
import com.minduel.battle.domain.BattleCommand.DiscussionReady;
import com.minduel.battle.domain.BattleCommand.FairnessVerdict;
import com.minduel.battle.domain.BattleCommand.Heartbeat;
import com.minduel.battle.domain.BattleCommand.LeaveBattle;
import com.minduel.battle.domain.BattleCommand.LeaveReason;
import com.minduel.battle.domain.BattleCommand.NextRoundReady;
import com.minduel.battle.domain.BattleCommand.SubmitFairnessResponse;
import com.minduel.battle.domain.BattleCommand.SubmitPeerScore;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

final class BattleCommandTest {
    private static final UUID ACTOR = UUID.randomUUID();
    private static final UUID BATTLE = UUID.randomUUID();
    private static final UUID CMD = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2026-07-21T15:00:00Z");

    @Test
    void sealedHierarchyCarriesCommonEnvelope() {
        BattleCommand command = new ConnectControl(ACTOR, BATTLE, CMD, 3L, NOW);
        assertEquals(ACTOR, command.actorAccountId());
        assertEquals(BATTLE, command.battleId());
        assertEquals(CMD, command.clientCommandId());
        assertEquals(3L, command.expectedSequence());
        assertEquals(NOW, command.receivedAt());
        assertInstanceOf(ConnectControl.class, command);
    }

    @Test
    void allPermittedCommandTypesConstruct() {
        assertTrue(new ConnectMedia(ACTOR, BATTLE, CMD, 0, NOW) instanceof BattleCommand);
        assertTrue(new CastCompetitionVote(ACTOR, BATTLE, CMD, 1, NOW, UUID.randomUUID())
                instanceof BattleCommand);
        assertTrue(new AnswerStarted(ACTOR, BATTLE, CMD, 2, NOW, 1, UUID.randomUUID())
                instanceof BattleCommand);
        assertTrue(new AnswerCompleted(ACTOR, BATTLE, CMD, 3, NOW, 1, UUID.randomUUID())
                instanceof BattleCommand);
        assertTrue(new SubmitPeerScore(ACTOR, BATTLE, CMD, 4, NOW, 1, UUID.randomUUID(), 7)
                instanceof BattleCommand);
        assertTrue(new SubmitFairnessResponse(ACTOR, BATTLE, CMD, 5, NOW, 1, FairnessVerdict.FAIR)
                instanceof BattleCommand);
        assertTrue(new DiscussionReady(ACTOR, BATTLE, CMD, 6, NOW, 1) instanceof BattleCommand);
        assertTrue(new NextRoundReady(ACTOR, BATTLE, CMD, 7, NOW, 1) instanceof BattleCommand);
        assertTrue(new LeaveBattle(ACTOR, BATTLE, CMD, 8, NOW, LeaveReason.USER_LEFT)
                instanceof BattleCommand);
        assertTrue(new Heartbeat(ACTOR, BATTLE, CMD, 9, NOW, 8) instanceof BattleCommand);
    }

    @Test
    void rejectsInvalidEnvelope() {
        assertThrows(
                NullPointerException.class,
                () -> new ConnectControl(null, BATTLE, CMD, 0, NOW));
        assertThrows(
                IllegalArgumentException.class,
                () -> new ConnectControl(ACTOR, BATTLE, CMD, -1, NOW));
        assertThrows(
                NullPointerException.class,
                () -> new Heartbeat(ACTOR, BATTLE, CMD, 0, null, 0));
    }

    @Test
    void peerScoreValidatesRangeAndNotSelf() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new SubmitPeerScore(ACTOR, BATTLE, CMD, 0, NOW, 1, UUID.randomUUID(), 11));
        assertThrows(
                IllegalArgumentException.class,
                () -> new SubmitPeerScore(ACTOR, BATTLE, CMD, 0, NOW, 1, ACTOR, 5));
        SubmitPeerScore ok =
                new SubmitPeerScore(ACTOR, BATTLE, CMD, 0, NOW, 4, UUID.randomUUID(), 10);
        assertEquals(10, ok.score());
        assertEquals(4, ok.roundNumber());
    }

    @Test
    void patternMatchExhaustiveStyle() {
        BattleCommand command =
                new LeaveBattle(ACTOR, BATTLE, CMD, 1, NOW, LeaveReason.SAFETY);
        String label = switch (command) {
            case ConnectControl c -> "control";
            case ConnectMedia c -> "media";
            case CastCompetitionVote c -> "vote";
            case AnswerStarted c -> "ans-start";
            case AnswerCompleted c -> "ans-end";
            case SubmitPeerScore c -> "score";
            case SubmitFairnessResponse c -> "fair";
            case DiscussionReady c -> "disc";
            case NextRoundReady c -> "ready";
            case LeaveBattle c -> c.reason().name();
            case Heartbeat c -> "hb";
        };
        assertEquals("SAFETY", label);
    }
}
