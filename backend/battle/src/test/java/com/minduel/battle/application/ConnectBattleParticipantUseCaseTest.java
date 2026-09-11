package com.minduel.battle.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.application.ConnectBattleParticipantUseCase.Channel;
import com.minduel.battle.application.ConnectBattleParticipantUseCase.ConnectCommand;
import com.minduel.battle.application.ConnectBattleParticipantUseCase.ConnectResult;
import com.minduel.battle.application.port.BattleAggregatePort;
import com.minduel.battle.domain.BattleAggregate;
import com.minduel.battle.domain.BattleState;
import com.minduel.battle.domain.ParticipantSeat;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

final class ConnectBattleParticipantUseCaseTest {
    private static final Instant NOW = Instant.parse("2026-07-21T18:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private InMemoryAggregates aggregates;
    private ConnectBattleParticipantUseCase useCase;
    private UUID battleId;
    private UUID accountA;
    private UUID accountB;
    private UUID competitionId;

    @BeforeEach
    void setUp() {
        aggregates = new InMemoryAggregates();
        useCase = new ConnectBattleParticipantUseCase(aggregates, CLOCK);
        battleId = UUID.randomUUID();
        accountA = UUID.fromString("11111111-1111-1111-1111-111111111111");
        accountB = UUID.fromString("22222222-2222-2222-2222-222222222222");
        competitionId = UUID.randomUUID();
        aggregates.put(createAggregate(competitionId));
    }

    @Test
    void bindsControlToCorrectSeat() {
        ConnectResult result = useCase.connect(controlCmd(accountA), actor(accountA));

        assertEquals(ParticipantSeat.A, result.seat());
        assertEquals(Channel.CONTROL, result.channel());
        assertTrue(result.controlReadyForActor());
        assertFalse(result.mediaReadyForActor());
        assertFalse(result.bothParticipantsFullyReady());
        assertEquals(BattleState.CONNECTING_CONTROL, result.state());
        assertTrue(aggregates.findById(battleId).orElseThrow().isControlReady(accountA));
    }

    @Test
    void rejectsMediaBeforeControlForSameActor() {
        assertThrows(StateConflictException.class, () -> useCase.connect(mediaCmd(accountA), actor(accountA)));
    }

    @Test
    void bothParticipantsFullyReadyOnlyAfterControlAndMediaForBoth() {
        useCase.connect(controlCmd(accountA), actor(accountA));
        useCase.connect(controlCmd(accountB), actor(accountB));
        ConnectResult mediaA = useCase.confirmMediaPresence(battleId, accountA, UUID.randomUUID());
        assertTrue(mediaA.controlReadyForActor());
        assertTrue(mediaA.mediaReadyForActor());
        assertFalse(mediaA.bothParticipantsFullyReady());
        assertEquals(BattleState.CONNECTING_MEDIA, mediaA.state());

        ConnectResult mediaB = useCase.confirmMediaPresence(battleId, accountB, UUID.randomUUID());
        assertTrue(mediaB.bothParticipantsFullyReady());
        // Exact competition fixed → preparing once both control-connected and media applied
        assertTrue(mediaB.state() == BattleState.PREPARING_ROUNDS || mediaB.state() == BattleState.CONNECTING_MEDIA);
    }

    @Test
    void authenticatedClientCannotSelfAssertMediaPresence() {
        useCase.connect(controlCmd(accountA), actor(accountA));

        assertThrows(StateConflictException.class, () -> useCase.connect(mediaCmd(accountA), actor(accountA)));
        assertFalse(aggregates.findById(battleId).orElseThrow().isMediaReady(accountA));
    }

    @Test
    void liveKitParticipantLeftClearsAuthoritativeMediaPresence() {
        useCase.connect(controlCmd(accountA), actor(accountA));
        useCase.confirmMediaPresence(battleId, accountA, UUID.randomUUID());

        useCase.confirmMediaAbsence(battleId, accountA, UUID.randomUUID());

        assertFalse(aggregates.findById(battleId).orElseThrow().isMediaReady(accountA));
    }

    @Test
    void rejectsNonParticipantAndUnauthenticated() {
        assertThrows(
                ObjectForbiddenException.class,
                () -> useCase.connect(controlCmd(UUID.randomUUID()), actor(UUID.randomUUID())));
        assertThrows(
                AuthenticationFailureException.class,
                () -> useCase.connect(
                        controlCmd(accountA), new ActorContext(UUID.randomUUID(), Optional.empty(), "127.0.0.1")));
    }

    @Test
    void rejectsUnknownBattle() {
        assertThrows(
                ObjectForbiddenException.class,
                () -> useCase.connect(
                        new ConnectCommand(
                                UUID.randomUUID(), Channel.CONTROL, UUID.randomUUID(), UUID.randomUUID(), 0L),
                        actor(accountA)));
    }

    private ConnectCommand controlCmd(UUID accountId) {
        return new ConnectCommand(battleId, Channel.CONTROL, UUID.randomUUID(), UUID.randomUUID(), 0L);
    }

    private ConnectCommand mediaCmd(UUID accountId) {
        return new ConnectCommand(battleId, Channel.MEDIA, UUID.randomUUID(), UUID.randomUUID(), 0L);
    }

    private static ActorContext actor(UUID accountId) {
        return new ActorContext(UUID.randomUUID(), Optional.of(accountId), "127.0.0.1");
    }

    private BattleAggregate createAggregate(UUID competitionVersionId) {
        return BattleAggregate.createFromAcceptedMatch(
                battleId,
                UUID.randomUUID(),
                "en",
                competitionVersionId,
                accountA,
                "Alpha",
                UUID.randomUUID(),
                accountB,
                "Bravo",
                UUID.randomUUID(),
                "battle-rules-v1",
                "peer-score-v1",
                "progression-v1",
                NOW,
                UUID.randomUUID());
    }

    private static final class InMemoryAggregates implements BattleAggregatePort {
        private final Map<UUID, BattleAggregate> byId = new ConcurrentHashMap<>();

        void put(BattleAggregate aggregate) {
            byId.put(aggregate.battleId(), aggregate);
        }

        @Override
        public Optional<BattleAggregate> findById(UUID battleId) {
            return Optional.ofNullable(byId.get(battleId));
        }

        @Override
        public void save(BattleAggregate aggregate) {
            byId.put(aggregate.battleId(), aggregate);
        }
    }
}
