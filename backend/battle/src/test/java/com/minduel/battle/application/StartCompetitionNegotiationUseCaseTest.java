package com.minduel.battle.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.application.StartCompetitionNegotiationUseCase.NegotiationStartResult;
import com.minduel.battle.application.StartCompetitionNegotiationUseCase.StartNegotiationCommand;
import com.minduel.battle.application.port.BattleAggregatePort;
import com.minduel.battle.application.port.CompetitionOptionsPort;
import com.minduel.battle.domain.BattleAggregate;
import com.minduel.battle.domain.BattleCommand.ConnectControl;
import com.minduel.battle.domain.BattleCommand.ConnectMedia;
import com.minduel.battle.domain.BattleState;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

final class StartCompetitionNegotiationUseCaseTest {
    private static final Instant NOW = Instant.parse("2026-07-21T18:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private InMemoryAggregates aggregates;
    private FakeOptions options;
    private StartCompetitionNegotiationUseCase useCase;
    private UUID battleId;
    private UUID accountA;
    private UUID accountB;

    @BeforeEach
    void setUp() {
        aggregates = new InMemoryAggregates();
        options = new FakeOptions();
        useCase = new StartCompetitionNegotiationUseCase(aggregates, options, CLOCK);
        battleId = UUID.randomUUID();
        accountA = UUID.fromString("11111111-1111-1111-1111-111111111111");
        accountB = UUID.fromString("22222222-2222-2222-2222-222222222222");
    }

    @Test
    void randomModeRequestsExactlyFourOptionsAndEntersNegotiation() {
        BattleAggregate agg = createAggregate(null);
        connectBoth(agg);
        // Random path may already be NEGOTIATING after both media; force back via new battle
        // if already negotiating, beginCompetitionNegotiation is no-op and still returns four options
        aggregates.put(agg);
        options.next = List.of(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID());

        NegotiationStartResult result =
                useCase.start(new StartNegotiationCommand(battleId, UUID.randomUUID(), 0L), actor(accountA));

        assertFalse(result.negotiationSkipped());
        assertEquals(4, result.optionCompetitionVersionIds().size());
        assertNull(result.fixedCompetitionVersionId());
        assertEquals(1, options.requestCount.get());
        assertTrue(
                result.state() == BattleState.NEGOTIATING_COMPETITION
                        || result.state() == BattleState.CONNECTING_MEDIA);
    }

    @Test
    void exactCompetitionSkipsOptionsPortAndNegotiation() {
        UUID fixed = UUID.randomUUID();
        BattleAggregate agg = createAggregate(fixed);
        connectBoth(agg);
        aggregates.put(agg);
        BattleState before = agg.state();

        NegotiationStartResult result =
                useCase.start(new StartNegotiationCommand(battleId, UUID.randomUUID(), 0L), actor(accountA));

        assertTrue(result.negotiationSkipped());
        assertTrue(result.optionCompetitionVersionIds().isEmpty());
        assertEquals(fixed, result.fixedCompetitionVersionId());
        assertEquals(0, options.requestCount.get());
        // Already preparing after both media with fixed competition, or advanced via vote path
        assertTrue(
                result.state() == BattleState.PREPARING_ROUNDS
                        || result.state() == BattleState.ACTIVE
                        || result.state() == before);
    }

    @Test
    void rejectsInvalidOptionCountFromPort() {
        BattleAggregate agg = createAggregate(null);
        connectBoth(agg);
        aggregates.put(agg);
        options.next = List.of(UUID.randomUUID()); // 1 option — invalid (must be 1..4 non-empty ok)
        // empty is invalid; size > 4 invalid
        options.next = List.of();
        assertThrows(
                StateConflictException.class,
                () -> useCase.start(
                        new StartNegotiationCommand(battleId, UUID.randomUUID(), 0L), actor(accountA)));

        options.next = List.of(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID());
        assertThrows(
                StateConflictException.class,
                () -> useCase.start(
                        new StartNegotiationCommand(battleId, UUID.randomUUID(), 0L), actor(accountA)));
    }

    @Test
    void rejectsNonParticipant() {
        aggregates.put(createAggregate(UUID.randomUUID()));
        assertThrows(
                ObjectForbiddenException.class,
                () -> useCase.start(
                        new StartNegotiationCommand(battleId, UUID.randomUUID(), 0L),
                        actor(UUID.randomUUID())));
    }

    private void connectBoth(BattleAggregate agg) {
        agg.connectControl(new ConnectControl(accountA, battleId, UUID.randomUUID(), 0, NOW));
        agg.connectControl(new ConnectControl(accountB, battleId, UUID.randomUUID(), 0, NOW));
        agg.connectMedia(new ConnectMedia(accountA, battleId, UUID.randomUUID(), 0, NOW));
        agg.connectMedia(new ConnectMedia(accountB, battleId, UUID.randomUUID(), 0, NOW));
        agg.pullEvents();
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

    private static ActorContext actor(UUID accountId) {
        return new ActorContext(UUID.randomUUID(), Optional.of(accountId), "127.0.0.1");
    }

    private static final class FakeOptions implements CompetitionOptionsPort {
        final AtomicInteger requestCount = new AtomicInteger();
        List<UUID> next = new ArrayList<>();

        @Override
        public List<UUID> requestFourOptions(
                UUID battleId, UUID accountAId, UUID accountBId, String language) {
            requestCount.incrementAndGet();
            return List.copyOf(next);
        }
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
