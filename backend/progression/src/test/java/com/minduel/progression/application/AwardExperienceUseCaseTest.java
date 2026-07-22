package com.minduel.progression.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.progression.application.AwardExperienceUseCase.AwardCommand;
import com.minduel.progression.application.AwardExperienceUseCase.AwardResult;
import com.minduel.progression.application.ExperienceCalculator.OutcomeClass;
import com.minduel.progression.application.ProgressionKillSwitchPolicy.Disposition;
import com.minduel.progression.domain.Experience;
import com.minduel.progression.domain.ExperienceAward;
import com.minduel.progression.domain.ExperienceAwardRepository;
import com.minduel.progression.domain.ParticipantProgression;
import com.minduel.progression.domain.ParticipantProgressionRepository;
import com.minduel.progression.domain.ProgressionTitle;
import java.math.BigDecimal;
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
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("1322 AwardExperienceUseCase")
final class AwardExperienceUseCaseTest {
    private static final Instant T0 = Instant.parse("2026-07-23T18:00:00Z");
    private static final Clock CLOCK = Clock.fixed(T0, ZoneOffset.UTC);

    private InMemoryAwards awards;
    private InMemoryProgressions progressions;
    private AwardExperienceUseCase useCase;
    private UUID battleId;
    private UUID accountId;

    @BeforeEach
    void setUp() {
        awards = new InMemoryAwards();
        progressions = new InMemoryProgressions();
        useCase = new AwardExperienceUseCase(
                awards,
                progressions,
                new ExperienceCalculator(),
                ProgressionKillSwitchPolicy.enabled(true),
                CLOCK);
        battleId = UUID.randomUUID();
        accountId = UUID.randomUUID();
    }

    @Test
    void insertsUniqueAwardAndUpdatesProgressionOnce() {
        progressions.create(new ParticipantProgression(
                accountId, new BigDecimal("10.00"), (short) 0, 0L, T0));

        AwardResult result = useCase.award(new AwardCommand(
                battleId, accountId, OutcomeClass.WINNER, 80, "progression-v1"));

        assertFalse(result.alreadyAwarded());
        assertTrue(result.visibleTotalChanged());
        assertEquals(new BigDecimal("0.80"), result.theoreticalGain());
        assertEquals(new BigDecimal("0.80"), result.appliedAmount());
        assertEquals(Experience.of("10.00"), result.previousTotal());
        assertEquals(Experience.of("10.80"), result.newVisibleTotal());
        assertEquals("APPLIED", result.award().status());
        assertNotNull(result.award().appliedAt());
        assertEquals(Disposition.APPLY_VISIBLE, result.disposition());

        ParticipantProgression live = progressions.findByAccountId(accountId).orElseThrow();
        assertEquals(new BigDecimal("10.80"), live.totalExperience());
        assertEquals(0L + 1L, live.version());
        assertEquals(1, awards.all().size());
    }

    @Test
    void secondCallIsIdempotentWithoutDoubleApply() {
        useCase.award(new AwardCommand(battleId, accountId, OutcomeClass.WINNER, 50, "progression-v1"));
        AwardResult replay =
                useCase.award(new AwardCommand(battleId, accountId, OutcomeClass.WINNER, 50, "progression-v1"));

        assertTrue(replay.alreadyAwarded());
        assertFalse(replay.visibleTotalChanged());
        assertEquals(1, awards.all().size());
        assertEquals(new BigDecimal("0.50"), progressions.findByAccountId(accountId).orElseThrow().totalExperience());
    }

    @Test
    void zeroGainForLoserDoesNotChangeVisibleTotal() {
        progressions.create(new ParticipantProgression(
                accountId, new BigDecimal("20.00"), (short) 0, 0L, T0));

        AwardResult result = useCase.award(new AwardCommand(
                battleId, accountId, OutcomeClass.LOSER, 90, "progression-v1"));

        assertEquals(new BigDecimal("0.00"), result.appliedAmount());
        assertFalse(result.visibleTotalChanged());
        assertEquals(Experience.of("20.00"), result.newVisibleTotal());
        assertEquals(new BigDecimal("20.00"), progressions.findByAccountId(accountId).orElseThrow().totalExperience());
        assertEquals(0L, progressions.findByAccountId(accountId).orElseThrow().version());
    }

    @Test
    void clampsAppliedAmountAtLifetimeCap() {
        progressions.create(new ParticipantProgression(
                accountId, new BigDecimal("999.50"), (short) 9, 0L, T0));

        AwardResult result = useCase.award(new AwardCommand(
                battleId, accountId, OutcomeClass.WINNER, 100, "progression-v1"));

        assertEquals(new BigDecimal("1.00"), result.theoreticalGain());
        assertEquals(new BigDecimal("0.50"), result.appliedAmount());
        assertEquals(Experience.of("1000.00"), result.newVisibleTotal());
        assertEquals(ProgressionTitle.MASTER_PLAYER, result.title());
    }

    @Test
    void createsProgressionRowWhenMissing() {
        AwardResult result = useCase.award(new AwardCommand(
                battleId, accountId, OutcomeClass.WINNER, 10, "progression-v1"));
        assertEquals(Experience.of("0.10"), result.newVisibleTotal());
        assertTrue(progressions.findByAccountId(accountId).isPresent());
    }

    private static final class InMemoryAwards implements ExperienceAwardRepository {
        private final Map<String, ExperienceAward> byBattleAccount = new ConcurrentHashMap<>();
        private final Map<UUID, ExperienceAward> byId = new ConcurrentHashMap<>();

        @Override
        public ExperienceAward create(ExperienceAward award) {
            String key = key(award.battleId(), award.accountId());
            if (byBattleAccount.containsKey(key)) {
                throw new IllegalStateException("duplicate award");
            }
            byBattleAccount.put(key, award);
            byId.put(award.id(), award);
            return award;
        }

        @Override
        public Optional<ExperienceAward> findByBattleAndAccount(UUID battleId, UUID accountId) {
            return Optional.ofNullable(byBattleAccount.get(key(battleId, accountId)));
        }

        @Override
        public List<ExperienceAward> findAccountAwards(UUID accountId) {
            return byBattleAccount.values().stream()
                    .filter(a -> a.accountId().equals(accountId))
                    .toList();
        }

        @Override
        public List<ExperienceAward> findPendingAwards() {
            return byBattleAccount.values().stream()
                    .filter(a -> "PENDING".equals(a.status()))
                    .toList();
        }

        @Override
        public boolean transition(UUID awardId, String expectedStatus, String nextStatus, Instant appliedAt) {
            ExperienceAward current = byId.get(awardId);
            if (current == null || !current.status().equals(expectedStatus)) {
                return false;
            }
            ExperienceAward next = new ExperienceAward(
                    current.id(),
                    current.battleId(),
                    current.accountId(),
                    current.amount(),
                    current.previousTotal(),
                    current.newTotal(),
                    nextStatus,
                    current.ruleVersion(),
                    current.createdAt(),
                    appliedAt);
            byId.put(awardId, next);
            byBattleAccount.put(key(next.battleId(), next.accountId()), next);
            return true;
        }

        List<ExperienceAward> all() {
            return new ArrayList<>(byBattleAccount.values());
        }

        private static String key(UUID battleId, UUID accountId) {
            return battleId + ":" + accountId;
        }
    }

    private static final class InMemoryProgressions implements ParticipantProgressionRepository {
        private final Map<UUID, ParticipantProgression> byAccount = new ConcurrentHashMap<>();

        @Override
        public ParticipantProgression create(ParticipantProgression progression) {
            byAccount.put(progression.accountId(), progression);
            return progression;
        }

        @Override
        public Optional<ParticipantProgression> findByAccountId(UUID accountId) {
            return Optional.ofNullable(byAccount.get(accountId));
        }

        @Override
        public List<ParticipantProgression> findByTitle(short titleIndex) {
            return byAccount.values().stream()
                    .filter(p -> p.titleIndex() == titleIndex)
                    .toList();
        }

        @Override
        public boolean applyExperience(
                UUID accountId, long expectedVersion, BigDecimal amount, short nextTitleIndex) {
            ParticipantProgression current = byAccount.get(accountId);
            if (current == null || current.version() != expectedVersion) {
                return false;
            }
            BigDecimal nextTotal = current.totalExperience().add(amount);
            ParticipantProgression updated = new ParticipantProgression(
                    accountId, nextTotal, nextTitleIndex, current.version() + 1, T0);
            byAccount.put(accountId, updated);
            return true;
        }
    }
}
