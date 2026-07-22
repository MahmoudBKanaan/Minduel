package com.minduel.progression;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
import com.minduel.progression.domain.ProgressionTitle;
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

/**
 * Ticket 1349: lifetime experience cap behaviour around 999.99 and 1000.00 (KB BR-033 / §14.6).
 */
@DisplayName("1349 Experience cap near 999.99 and 1000.00")
final class ExperienceCapTest {
    private static final Instant T0 = Instant.parse("2026-07-25T12:00:00Z");
    private static final Clock CLOCK = Clock.fixed(T0, ZoneOffset.UTC);

    @Test
    void acceptsNineNineNinePointNineNineAndOneThousand() {
        Experience justUnder = Experience.of("999.99");
        Experience atCap = Experience.of("1000.00");
        assertFalse(justUnder.isAtCap());
        assertTrue(atCap.isAtCap());
        assertEquals(Experience.MAX, atCap.value());
    }

    @Test
    void rejectsAboveCap() {
        assertThrows(IllegalArgumentException.class, () -> Experience.of("1000.01"));
        assertThrows(IllegalArgumentException.class, () -> Experience.of("1001.00"));
    }

    @Test
    void addExactFailsWhenCrossingCapFromNineNineNinePointNineNine() {
        Experience base = Experience.of("999.99");
        assertThrows(IllegalArgumentException.class, () -> base.addExact(Experience.of("0.02")));
        assertEquals(Experience.of("1000.00"), base.addExact(Experience.of("0.01")));
    }

    @Test
    void addClampedCapsAtOneThousandFromNineNineNinePointNineNine() {
        Experience base = Experience.of("999.99");
        assertEquals(Experience.of("1000.00"), base.addClamped(Experience.of("0.01")));
        assertEquals(Experience.of("1000.00"), base.addClamped(Experience.of("0.50")));
        assertEquals(Experience.of("1000.00"), base.addClamped(Experience.of("1.00")));
        assertTrue(base.addClamped(Experience.of("1.00")).isAtCap());
    }

    @Test
    void clampedDeltaFromNineNineNinePointNineNineYieldsOneCentRoom() {
        Experience previous = Experience.of("999.99");
        assertEquals(Experience.of("0.01"), previous.remainingToCap());
        assertEquals(Experience.of("0.01"), previous.clampedDelta(Experience.of("1.00")));
        assertEquals(Experience.of("0.01"), previous.clampedDelta(Experience.of("0.01")));
        assertEquals(Experience.zero(), Experience.of("1000.00").remainingToCap());
        assertEquals(Experience.zero(), Experience.of("1000.00").clampedDelta(Experience.of("0.50")));
    }

    @Test
    void awardNearCapAppliesOnlyRemainingRoomToOneThousand() {
        InMemoryAwards awards = new InMemoryAwards();
        InMemoryProgressions progressions = new InMemoryProgressions();
        UUID accountId = UUID.randomUUID();
        progressions.create(new ParticipantProgression(
                accountId, new BigDecimal("999.99"), (short) 9, 0L, T0));

        AwardExperienceUseCase useCase = new AwardExperienceUseCase(
                awards,
                progressions,
                new ExperienceCalculator(),
                ProgressionKillSwitchPolicy.enabled(true),
                CLOCK);

        AwardResult result = useCase.award(new AwardCommand(
                UUID.randomUUID(), accountId, OutcomeClass.WINNER, 100, "progression-v1"));

        assertEquals(new BigDecimal("1.00"), result.theoreticalGain());
        assertEquals(new BigDecimal("0.01"), result.appliedAmount());
        assertEquals(Experience.of("999.99"), result.previousTotal());
        assertEquals(Experience.of("1000.00"), result.newVisibleTotal());
        assertEquals(ProgressionTitle.MASTER_PLAYER, result.title());
        assertEquals(
                new BigDecimal("1000.00"),
                progressions.findByAccountId(accountId).orElseThrow().totalExperience());
    }

    @Test
    void awardAtCapAppliesZeroDelta() {
        InMemoryAwards awards = new InMemoryAwards();
        InMemoryProgressions progressions = new InMemoryProgressions();
        UUID accountId = UUID.randomUUID();
        progressions.create(new ParticipantProgression(
                accountId, new BigDecimal("1000.00"), (short) 9, 2L, T0));

        AwardExperienceUseCase useCase = new AwardExperienceUseCase(
                awards,
                progressions,
                new ExperienceCalculator(),
                ProgressionKillSwitchPolicy.enabled(true),
                CLOCK);

        AwardResult result = useCase.award(new AwardCommand(
                UUID.randomUUID(), accountId, OutcomeClass.WINNER, 80, "progression-v1"));

        assertEquals(new BigDecimal("0.80"), result.theoreticalGain());
        assertEquals(new BigDecimal("0.00"), result.appliedAmount());
        assertEquals(Experience.of("1000.00"), result.newVisibleTotal());
        assertFalse(result.visibleTotalChanged());
        assertEquals(2L, progressions.findByAccountId(accountId).orElseThrow().version());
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
            ParticipantProgression current = byAccount.get(accountId);
            if (current == null || current.version() != expectedVersion) {
                return false;
            }
            byAccount.put(
                    accountId,
                    new ParticipantProgression(
                            accountId,
                            current.totalExperience().add(amount),
                            nextTitleIndex,
                            current.version() + 1,
                            T0));
            return true;
        }
    }
}
