package com.minduel.progression.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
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
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("1323 ProgressionKillSwitchPolicy")
final class ProgressionKillSwitchPolicyTest {
    private static final Instant T0 = Instant.parse("2026-07-23T18:30:00Z");
    private static final Clock CLOCK = Clock.fixed(T0, ZoneOffset.UTC);

    @Test
    void enabledPolicyAppliesVisible() {
        ProgressionKillSwitchPolicy policy = ProgressionKillSwitchPolicy.enabled(true);
        assertTrue(policy.isProgressionEnabled());
        assertEquals(Disposition.APPLY_VISIBLE, policy.disposition());
        assertTrue(policy.mayApplyVisibleTotalChange());
    }

    @Test
    void disabledPolicyHoldsPending() {
        ProgressionKillSwitchPolicy policy = ProgressionKillSwitchPolicy.enabled(false);
        assertTrue(policy.isProgressionDisabled());
        assertEquals(Disposition.HOLD_PENDING, policy.disposition());
        assertFalse(policy.mayApplyVisibleTotalChange());
    }

    @Test
    void fromKillSwitchesRecognisesKeys() {
        assertTrue(ProgressionKillSwitchPolicy.fromKillSwitches(Map.of()).isProgressionEnabled());
        assertTrue(ProgressionKillSwitchPolicy.fromKillSwitches(
                        Map.of(ProgressionKillSwitchPolicy.SWITCH_KEY, true))
                .isProgressionDisabled());
        assertTrue(ProgressionKillSwitchPolicy.fromKillSwitches(Map.of("kill.progression", true))
                .isProgressionDisabled());
        assertTrue(ProgressionKillSwitchPolicy.fromKillSwitches(Map.of("progression", true))
                .isProgressionDisabled());
    }

    @Test
    void whenDisabledFinaliseStoresPendingWithoutVisibleTotalChange() {
        InMemoryAwards awards = new InMemoryAwards();
        InMemoryProgressions progressions = new InMemoryProgressions();
        UUID accountId = UUID.randomUUID();
        progressions.create(new ParticipantProgression(
                accountId, new BigDecimal("42.00"), (short) 0, 0L, T0));

        AwardExperienceUseCase useCase = new AwardExperienceUseCase(
                awards,
                progressions,
                new ExperienceCalculator(),
                ProgressionKillSwitchPolicy.enabled(false),
                CLOCK);

        AwardResult result = useCase.award(new AwardCommand(
                UUID.randomUUID(), accountId, OutcomeClass.WINNER, 90, "progression-v1"));

        assertEquals(Disposition.HOLD_PENDING, result.disposition());
        assertEquals("PENDING", result.award().status());
        assertNull(result.award().appliedAt());
        assertFalse(result.visibleTotalChanged());
        assertEquals(new BigDecimal("0.90"), result.appliedAmount());
        assertEquals(Experience.of("42.00"), result.previousTotal());
        assertEquals(Experience.of("42.00"), result.newVisibleTotal());
        // Prospective new total stored on award for later apply
        assertEquals(new BigDecimal("42.90"), result.award().newTotal());
        // Visible progression row unchanged
        ParticipantProgression live = progressions.findByAccountId(accountId).orElseThrow();
        assertEquals(new BigDecimal("42.00"), live.totalExperience());
        assertEquals(0L, live.version());
        assertEquals(1, awards.findPendingAwards().size());
    }

    @Test
    void pendingReplayDoesNotChangeVisibleTotal() {
        InMemoryAwards awards = new InMemoryAwards();
        InMemoryProgressions progressions = new InMemoryProgressions();
        UUID accountId = UUID.randomUUID();
        UUID battleId = UUID.randomUUID();
        progressions.create(new ParticipantProgression(
                accountId, new BigDecimal("5.00"), (short) 0, 0L, T0));

        AwardExperienceUseCase useCase = new AwardExperienceUseCase(
                awards,
                progressions,
                new ExperienceCalculator(),
                ProgressionKillSwitchPolicy.enabled(false),
                CLOCK);

        useCase.award(new AwardCommand(battleId, accountId, OutcomeClass.WINNER, 40, "progression-v1"));
        AwardResult replay =
                useCase.award(new AwardCommand(battleId, accountId, OutcomeClass.WINNER, 40, "progression-v1"));

        assertTrue(replay.alreadyAwarded());
        assertEquals(Experience.of("5.00"), replay.newVisibleTotal());
        assertEquals(new BigDecimal("5.00"), progressions.findByAccountId(accountId).orElseThrow().totalExperience());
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
            return store.values().stream().filter(a -> "PENDING".equals(a.status())).toList();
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
            throw new AssertionError("visible progression must not change under kill switch");
        }
    }
}
