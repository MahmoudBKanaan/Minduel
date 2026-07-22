package com.minduel.progression;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.progression.application.AwardExperienceUseCase;
import com.minduel.progression.application.AwardExperienceUseCase.AwardCommand;
import com.minduel.progression.application.AwardExperienceUseCase.AwardResult;
import com.minduel.progression.application.ExperienceCalculator;
import com.minduel.progression.application.ExperienceCalculator.OutcomeClass;
import com.minduel.progression.application.ProgressionKillSwitchPolicy;
import com.minduel.progression.domain.ExperienceAward;
import com.minduel.progression.domain.ExperienceAwardRepository;
import com.minduel.progression.domain.ParticipantProgression;
import com.minduel.progression.domain.ParticipantProgressionRepository;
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
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Ticket 1350: parallel finalisation awards experience once per battle/account (KB BR-034 /
 * unique award constraint).
 */
@DisplayName("1350 ExperienceAward concurrency — award once")
final class ExperienceAwardConcurrencyTest {
    private static final Instant T0 = Instant.parse("2026-07-25T13:00:00Z");
    private static final Clock CLOCK = Clock.fixed(T0, ZoneOffset.UTC);

    @Test
    void parallelFinalisationAwardsExactlyOnce() throws Exception {
        ConcurrentAwards awards = new ConcurrentAwards();
        ConcurrentProgressions progressions = new ConcurrentProgressions();
        UUID battleId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        progressions.create(new ParticipantProgression(
                accountId, new BigDecimal("10.00"), (short) 0, 0L, T0));

        AwardExperienceUseCase useCase = new AwardExperienceUseCase(
                awards,
                progressions,
                new ExperienceCalculator(),
                ProgressionKillSwitchPolicy.enabled(true),
                CLOCK);

        AwardCommand command =
                new AwardCommand(battleId, accountId, OutcomeClass.WINNER, 50, "progression-v1");

        int workers = 8;
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger firstTimeAwards = new AtomicInteger();
        AtomicInteger idempotentReplays = new AtomicInteger();
        List<AwardResult> results = new ArrayList<>();

        try (var executor = Executors.newFixedThreadPool(workers)) {
            List<Future<AwardResult>> futures = new ArrayList<>(workers);
            for (int i = 0; i < workers; i++) {
                futures.add(executor.submit(() -> {
                    start.await();
                    return awardIdempotent(useCase, command);
                }));
            }
            start.countDown();
            for (Future<AwardResult> future : futures) {
                AwardResult result = future.get();
                results.add(result);
                if (result.alreadyAwarded()) {
                    idempotentReplays.incrementAndGet();
                } else {
                    firstTimeAwards.incrementAndGet();
                }
            }
        }

        assertEquals(1, firstTimeAwards.get());
        assertEquals(workers - 1, idempotentReplays.get());
        assertEquals(1, awards.size());
        assertEquals(1, awards.findAccountAwards(accountId).size());

        ParticipantProgression live = progressions.findByAccountId(accountId).orElseThrow();
        assertEquals(new BigDecimal("10.50"), live.totalExperience());
        assertEquals(1L, live.version());

        assertTrue(results.stream().allMatch(r -> r.award().battleId().equals(battleId)));
        assertTrue(results.stream().allMatch(r -> r.award().accountId().equals(accountId)));
        assertEquals(
                1,
                results.stream().map(r -> r.award().id()).distinct().count());
    }

    @Test
    void twoWayRaceAllowsSingleFirstTimeAward() throws Exception {
        ConcurrentAwards awards = new ConcurrentAwards();
        ConcurrentProgressions progressions = new ConcurrentProgressions();
        UUID battleId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        progressions.create(new ParticipantProgression(
                accountId, BigDecimal.ZERO.setScale(2), (short) 0, 0L, T0));

        AwardExperienceUseCase useCase = new AwardExperienceUseCase(
                awards,
                progressions,
                new ExperienceCalculator(),
                ProgressionKillSwitchPolicy.enabled(true),
                CLOCK);
        AwardCommand command =
                new AwardCommand(battleId, accountId, OutcomeClass.WINNER, 100, "progression-v1");

        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            Future<AwardResult> a = executor.submit(() -> {
                start.await();
                return awardIdempotent(useCase, command);
            });
            Future<AwardResult> b = executor.submit(() -> {
                start.await();
                return awardIdempotent(useCase, command);
            });
            start.countDown();
            long firstTime = List.of(a.get(), b.get()).stream().filter(r -> !r.alreadyAwarded()).count();
            assertEquals(1L, firstTime);
        }
        assertEquals(1, awards.size());
        assertEquals(
                new BigDecimal("1.00"),
                progressions.findByAccountId(accountId).orElseThrow().totalExperience());
    }

    /**
     * Simulates finalisation retry after unique-constraint conflict: first successful insert wins;
     * losers re-enter and observe the idempotent award.
     */
    private static AwardResult awardIdempotent(AwardExperienceUseCase useCase, AwardCommand command) {
        try {
            return useCase.award(command);
        } catch (IllegalStateException concurrent) {
            AwardResult retry = useCase.award(command);
            assertTrue(retry.alreadyAwarded(), "retry after conflict must be idempotent");
            return retry;
        }
    }

    /**
     * Race-safe award store: only the first {@code create} for a battle/account key wins; concurrent
     * creators fail with {@link IllegalStateException} (unique index).
     */
    private static final class ConcurrentAwards implements ExperienceAwardRepository {
        private final ConcurrentHashMap<String, ExperienceAward> byBattleAccount = new ConcurrentHashMap<>();

        @Override
        public ExperienceAward create(ExperienceAward award) {
            String key = key(award.battleId(), award.accountId());
            ExperienceAward existing = byBattleAccount.putIfAbsent(key, award);
            if (existing != null) {
                throw new IllegalStateException("duplicate award for " + key);
            }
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
            return List.of();
        }

        @Override
        public boolean transition(UUID awardId, String expectedStatus, String nextStatus, Instant appliedAt) {
            return false;
        }

        int size() {
            return byBattleAccount.size();
        }

        private static String key(UUID battleId, UUID accountId) {
            return battleId + ":" + accountId;
        }
    }

    private static final class ConcurrentProgressions implements ParticipantProgressionRepository {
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
        public synchronized boolean applyExperience(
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
