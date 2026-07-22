package com.minduel.battle.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.application.CreateBattleFromAcceptedMatchUseCase.CreateBattleCommand;
import com.minduel.battle.application.CreateBattleFromAcceptedMatchUseCase.CreateBattleResult;
import com.minduel.battle.domain.Battle;
import com.minduel.battle.domain.BattleEvent;
import com.minduel.battle.domain.BattleEvent.BattleCreated;
import com.minduel.battle.domain.BattleParticipant;
import com.minduel.battle.domain.BattleParticipantRepository;
import com.minduel.battle.domain.BattleRepository;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

final class CreateBattleFromAcceptedMatchUseCaseTest {
    private static final Instant NOW = Instant.parse("2026-07-21T18:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private InMemoryBattles battles;
    private InMemoryParticipants participants;
    private CreateBattleFromAcceptedMatchUseCase useCase;
    private UUID matchId;
    private UUID accountA;
    private UUID accountB;
    private UUID competitionId;

    @BeforeEach
    void setUp() {
        battles = new InMemoryBattles();
        participants = new InMemoryParticipants();
        useCase = new CreateBattleFromAcceptedMatchUseCase(battles, participants, CLOCK);
        matchId = UUID.randomUUID();
        // Ensure A < B lexicographically for seat ordering
        accountA = UUID.fromString("11111111-1111-1111-1111-111111111111");
        accountB = UUID.fromString("22222222-2222-2222-2222-222222222222");
        competitionId = UUID.randomUUID();
    }

    @Test
    void createsBattleSeatsLanguageCompetitionAndSnapshots() {
        CreateBattleResult result = useCase.create(command(), actor(accountA));

        assertEquals(BattleState.RESERVED, result.state());
        assertEquals("en", result.language());
        assertEquals(competitionId, result.competitionVersionId());
        assertEquals(accountA, result.accountAId());
        assertEquals(accountB, result.accountBId());

        Battle stored = battles.findById(result.battleId()).orElseThrow();
        assertEquals(matchId, stored.matchReservationId());
        assertEquals("RESERVED", stored.state());
        assertEquals("en", stored.language());
        assertEquals(competitionId, stored.competitionVersionId());
        assertEquals(0, stored.currentRound());

        List<BattleParticipant> seats = participants.findBattleParticipants(result.battleId());
        assertEquals(2, seats.size());
        BattleParticipant seatA = seats.stream().filter(p -> "A".equals(p.seat())).findFirst().orElseThrow();
        BattleParticipant seatB = seats.stream().filter(p -> "B".equals(p.seat())).findFirst().orElseThrow();
        assertEquals(accountA, seatA.accountId());
        assertEquals(accountB, seatB.accountId());
        assertEquals("Alpha", seatA.publicAliasSnapshot());
        assertEquals("Bravo", seatB.publicAliasSnapshot());
        assertFalseConnected(seatA, seatB);

        assertEquals(1, result.events().size());
        assertTrue(result.events().get(0) instanceof BattleCreated);
    }

    @Test
    void ordersAccountsCanonicallyOntoSeats() {
        // Pass accounts reversed — command normalises so lower UUID is A.
        CreateBattleCommand reversed = new CreateBattleCommand(
                matchId,
                "ar",
                competitionId,
                accountB,
                "Bravo",
                UUID.randomUUID(),
                accountA,
                "Alpha",
                UUID.randomUUID(),
                null,
                null,
                null);
        CreateBattleResult result = useCase.createFromReservation(reversed, UUID.randomUUID());
        assertEquals(accountA, result.accountAId());
        assertEquals(accountB, result.accountBId());
        assertEquals("ar", result.language());
    }

    @Test
    void rejectsDuplicateCreateForSameReservation() {
        useCase.create(command(), actor(accountA));
        assertThrows(StateConflictException.class, () -> useCase.create(command(), actor(accountB)));
    }

    @Test
    void rejectsNonParticipantActor() {
        assertThrows(
                ObjectForbiddenException.class,
                () -> useCase.create(command(), actor(UUID.randomUUID())));
        assertThrows(
                AuthenticationFailureException.class,
                () -> useCase.create(
                        command(), new ActorContext(UUID.randomUUID(), Optional.empty(), "x")));
    }

    private CreateBattleCommand command() {
        return new CreateBattleCommand(
                matchId,
                "en",
                competitionId,
                accountA,
                "Alpha",
                UUID.randomUUID(),
                accountB,
                "Bravo",
                UUID.randomUUID(),
                "battle-rules-v1",
                "peer-score-v1",
                "progression-v1");
    }

    private static ActorContext actor(UUID accountId) {
        return new ActorContext(UUID.randomUUID(), Optional.of(accountId), "127.0.0.1");
    }

    private static void assertFalseConnected(BattleParticipant a, BattleParticipant b) {
        assertEquals(false, a.connected());
        assertEquals(false, b.connected());
    }

    private static final class InMemoryBattles implements BattleRepository {
        private final Map<UUID, Battle> byId = new ConcurrentHashMap<>();
        private final Map<UUID, Battle> byMatch = new ConcurrentHashMap<>();

        @Override
        public Battle create(Battle battle) {
            byId.put(battle.id(), battle);
            byMatch.put(battle.matchReservationId(), battle);
            return battle;
        }

        @Override
        public Optional<Battle> findById(UUID id) {
            return Optional.ofNullable(byId.get(id));
        }

        @Override
        public Optional<Battle> findByMatchReservation(UUID matchReservationId) {
            return Optional.ofNullable(byMatch.get(matchReservationId));
        }

        @Override
        public boolean transition(
                UUID id,
                long expectedVersion,
                long expectedSequence,
                String expectedState,
                String nextState,
                int currentRound,
                long nextSequence,
                Instant startedAt,
                Instant completedAt,
                String terminationReason) {
            return false;
        }
    }

    private static final class InMemoryParticipants implements BattleParticipantRepository {
        private final Map<UUID, List<BattleParticipant>> byBattle = new ConcurrentHashMap<>();

        @Override
        public BattleParticipant assignSeat(BattleParticipant participant) {
            byBattle.computeIfAbsent(participant.battleId(), k -> new ArrayList<>()).add(participant);
            return participant;
        }

        @Override
        public Optional<BattleParticipant> findByBattleAndAccount(UUID battleId, UUID accountId) {
            return findBattleParticipants(battleId).stream()
                    .filter(p -> p.accountId().equals(accountId))
                    .findFirst();
        }

        @Override
        public List<BattleParticipant> findBattleParticipants(UUID battleId) {
            return List.copyOf(byBattle.getOrDefault(battleId, List.of()));
        }

        @Override
        public boolean changeConnection(UUID participantId, boolean expectedConnected, boolean connected) {
            return false;
        }

        @Override
        public boolean markLeft(UUID participantId, boolean expectedConnected, Instant leftAt) {
            return false;
        }
    }
}
