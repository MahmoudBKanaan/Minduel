package com.minduel.progression;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.minduel.progression.application.AwardExperienceUseCase;
import com.minduel.progression.application.AwardExperienceUseCase.AwardCommand;
import com.minduel.progression.application.AwardExperienceUseCase.AwardResult;
import com.minduel.progression.application.ExperienceCalculator;
import com.minduel.progression.application.ExperienceCalculator.OutcomeClass;
import com.minduel.progression.application.ProgressionKillSwitchPolicy;
import com.minduel.progression.domain.Experience;
import com.minduel.progression.domain.ExperienceAward;
import com.minduel.progression.domain.ExperienceAwardRepository;
import com.minduel.progression.domain.ParticipantProgression;
import com.minduel.progression.domain.ParticipantProgressionRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Ticket 1351: no experience for loss, tie, cancellation, forfeit or double disqualification (KB
 * FR-035 / §14.6 / §16.3).
 */
@DisplayName("1351 NoExperienceOutcomes")
final class NoExperienceOutcomesTest {
    private static final Instant T0 = Instant.parse("2026-07-25T14:00:00Z");
    private static final Clock CLOCK = Clock.fixed(T0, ZoneOffset.UTC);

    private final ExperienceCalculator calculator = new ExperienceCalculator();
    private InMemoryAwards awards;
    private InMemoryProgressions progressions;
    private AwardExperienceUseCase useCase;
    private UUID accountId;

    @BeforeEach
    void setUp() {
        awards = new InMemoryAwards();
        progressions = new InMemoryProgressions();
        useCase = new AwardExperienceUseCase(
                awards,
                progressions,
                calculator,
                ProgressionKillSwitchPolicy.enabled(true),
                CLOCK);
        accountId = UUID.randomUUID();
        progressions.create(new ParticipantProgression(
                accountId, new BigDecimal("25.00"), (short) 0, 0L, T0));
    }

    @ParameterizedTest(name = "{0} yields zero gain")
    @EnumSource(
            value = OutcomeClass.class,
            names = {"LOSER", "TIE", "CANCELLATION", "FORFEIT", "DOUBLE_DISQUALIFICATION"})
    void calculatorReturnsZeroForNonWinnerOutcomes(OutcomeClass outcome) {
        assertEquals(ExperienceCalculator.ZERO, calculator.calculate(outcome, 0));
        assertEquals(ExperienceCalculator.ZERO, calculator.calculate(outcome, 50));
        assertEquals(ExperienceCalculator.ZERO, calculator.calculate(outcome, 100));
    }

    @ParameterizedTest
    @MethodSource("flagCombinations")
    void calculateForResultReturnsZeroForNonWinnerFlags(
            boolean isWinner,
            boolean doubleDq,
            boolean tie,
            boolean cancelled,
            boolean forfeited) {
        assertEquals(
                ExperienceCalculator.ZERO,
                calculator.calculateForResult(isWinner, doubleDq, tie, cancelled, forfeited, 90));
    }

    static Stream<Arguments> flagCombinations() {
        return Stream.of(
                Arguments.of(false, false, false, false, false), // loss
                Arguments.of(false, false, true, false, false), // tie
                Arguments.of(true, false, false, true, false), // cancellation overrides winner flag
                Arguments.of(true, false, false, false, true), // forfeit
                Arguments.of(true, true, false, false, false), // double DQ
                Arguments.of(false, true, false, false, false));
    }

    @ParameterizedTest(name = "award path {0} does not change visible total")
    @EnumSource(
            value = OutcomeClass.class,
            names = {"LOSER", "TIE", "CANCELLATION", "FORFEIT", "DOUBLE_DISQUALIFICATION"})
    void awardUseCaseDoesNotChangeVisibleTotal(OutcomeClass outcome) {
        BigDecimal before = progressions.findByAccountId(accountId).orElseThrow().totalExperience();
        long versionBefore = progressions.findByAccountId(accountId).orElseThrow().version();

        AwardResult result = useCase.award(new AwardCommand(
                UUID.randomUUID(), accountId, outcome, 100, "progression-v1"));

        assertEquals(new BigDecimal("0.00"), result.theoreticalGain());
        assertEquals(new BigDecimal("0.00"), result.appliedAmount());
        assertEquals(Experience.of("25.00"), result.previousTotal());
        assertEquals(Experience.of("25.00"), result.newVisibleTotal());
        assertFalse(result.visibleTotalChanged());
        assertEquals(before, progressions.findByAccountId(accountId).orElseThrow().totalExperience());
        assertEquals(versionBefore, progressions.findByAccountId(accountId).orElseThrow().version());
        assertEquals(new BigDecimal("0.00"), result.award().amount());
    }

    @Test
    void lossIsDistinctFromWinner() {
        assertEquals(
                new BigDecimal("0.90"),
                calculator.calculate(OutcomeClass.WINNER, 90));
        assertEquals(
                ExperienceCalculator.ZERO,
                calculator.calculate(OutcomeClass.LOSER, 90));
    }

    private static final class InMemoryAwards implements ExperienceAwardRepository {
        private final Map<String, ExperienceAward> store = new ConcurrentHashMap<>();

        @Override
        public ExperienceAward create(ExperienceAward award) {
            store.put(award.battleId() + ":" + award.accountId(), award);
            return award;
        }

        @Override
        public Optional<ExperienceAward> findByBattleAndAccount(UUID battleId, UUID accountId) {
            return Optional.ofNullable(store.get(battleId + ":" + accountId));
        }

        @Override
        public List<ExperienceAward> findAccountAwards(UUID accountId) {
            return store.values().stream().filter(a -> a.accountId().equals(accountId)).toList();
        }

        @Override
        public List<ExperienceAward> findPendingAwards() {
            return List.of();
        }

        @Override
        public boolean transition(UUID awardId, String expectedStatus, String nextStatus, Instant appliedAt) {
            return false;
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
            return List.of();
        }

        @Override
        public boolean applyExperience(
                UUID accountId, long expectedVersion, BigDecimal amount, short nextTitleIndex) {
            throw new AssertionError("non-winner outcomes must not apply experience");
        }
    }
}
