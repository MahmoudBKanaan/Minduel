package com.minduel.progression.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.progression.application.ProgressionFraudPolicy.HoldResult;
import com.minduel.progression.application.ProgressionFraudPolicy.SuspicionSignals;
import com.minduel.progression.domain.ExperienceAward;
import com.minduel.progression.domain.ExperienceAwardRepository;
import com.minduel.progression.domain.ProgressionIntegrityAction;
import com.minduel.progression.domain.ProgressionIntegrityActionRepository;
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

@DisplayName("1325 ProgressionFraudPolicy")
final class ProgressionFraudPolicyTest {
    private static final Instant T0 = Instant.parse("2026-07-24T10:00:00Z");
    private static final Clock CLOCK = Clock.fixed(T0, ZoneOffset.UTC);

    private InMemoryAwards awards;
    private InMemoryIntegrity integrity;
    private ProgressionFraudPolicy policy;

    @BeforeEach
    void setUp() {
        awards = new InMemoryAwards();
        integrity = new InMemoryIntegrity();
        policy = new ProgressionFraudPolicy(awards, integrity, CLOCK);
    }

    @Test
    void placesSuspiciousPendingAwardOnHeldWithAudit() {
        ExperienceAward pending = awards.create(award("PENDING", null));
        HoldResult result = policy.holdSuspiciousAward(
                pending, UUID.randomUUID(), "FARMING_PAIR", new SuspicionSignals(true, true, false, false, false));

        assertTrue(result.held());
        assertFalse(result.alreadyHeld());
        assertEquals("HELD", result.award().status());
        assertNotNull(result.integrityAction());
        assertEquals("HOLD", result.integrityAction().action());
        assertEquals("FARMING_PAIR", result.integrityAction().reasonCode());
        assertEquals(
                "HELD",
                awards.findByBattleAndAccount(pending.battleId(), pending.accountId())
                        .orElseThrow()
                        .status());
        // Historical award amounts untouched
        assertEquals(pending.amount(), result.award().amount());
        assertEquals(pending.previousTotal(), result.award().previousTotal());
        assertEquals(pending.newTotal(), result.award().newTotal());
    }

    @Test
    void neverMutatesPeerScoresOrBattleResults() {
        assertFalse(policy.mutatesPeerScoresOrBattleResults());
    }

    @Test
    void requiresSuspicionSignals() {
        ExperienceAward pending = awards.create(award("PENDING", null));
        assertThrows(
                IllegalArgumentException.class,
                () -> policy.holdSuspiciousAward(pending, UUID.randomUUID(), "X", SuspicionSignals.none()));
    }

    @Test
    void alreadyHeldIsIdempotent() {
        ExperienceAward held = awards.create(award("HELD", null));
        HoldResult result = policy.holdSuspiciousAward(held, UUID.randomUUID(), null, SuspicionSignals.operatorFlag());
        assertTrue(result.alreadyHeld());
        assertFalse(result.held());
        assertEquals(0, integrity.all().size());
    }

    @Test
    void cannotHoldReversed() {
        ExperienceAward reversed = awards.create(award("REVERSED", null));
        assertThrows(
                IllegalStateException.class,
                () -> policy.holdSuspiciousAward(reversed, UUID.randomUUID(), "X", SuspicionSignals.operatorFlag()));
    }

    private ExperienceAward award(String status, Instant appliedAt) {
        return new ExperienceAward(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                new BigDecimal("0.50"),
                new BigDecimal("10.00"),
                new BigDecimal("10.50"),
                status,
                "progression-v1",
                T0.minusSeconds(60),
                appliedAt);
    }

    private static final class InMemoryAwards implements ExperienceAwardRepository {
        private final Map<UUID, ExperienceAward> byId = new ConcurrentHashMap<>();
        private final Map<String, ExperienceAward> byBattleAccount = new ConcurrentHashMap<>();

        @Override
        public ExperienceAward create(ExperienceAward award) {
            byId.put(award.id(), award);
            byBattleAccount.put(award.battleId() + ":" + award.accountId(), award);
            return award;
        }

        @Override
        public Optional<ExperienceAward> findByBattleAndAccount(UUID battleId, UUID accountId) {
            return Optional.ofNullable(byBattleAccount.get(battleId + ":" + accountId));
        }

        @Override
        public List<ExperienceAward> findAccountAwards(UUID accountId) {
            return byId.values().stream()
                    .filter(a -> a.accountId().equals(accountId))
                    .toList();
        }

        @Override
        public List<ExperienceAward> findPendingAwards() {
            return byId.values().stream()
                    .filter(a -> "PENDING".equals(a.status()))
                    .toList();
        }

        @Override
        public boolean transition(UUID awardId, String expectedStatus, String nextStatus, Instant appliedAt) {
            ExperienceAward current = byId.get(awardId);
            if (current == null || !current.status().equals(expectedStatus)) {
                return false;
            }
            Instant nextApplied = appliedAt != null ? appliedAt : current.appliedAt();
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
                    nextApplied);
            byId.put(awardId, next);
            byBattleAccount.put(next.battleId() + ":" + next.accountId(), next);
            return true;
        }
    }

    private static final class InMemoryIntegrity implements ProgressionIntegrityActionRepository {
        private final List<ProgressionIntegrityAction> actions = new ArrayList<>();

        @Override
        public ProgressionIntegrityAction record(ProgressionIntegrityAction action) {
            actions.add(action);
            return action;
        }

        @Override
        public Optional<ProgressionIntegrityAction> findById(UUID id) {
            return actions.stream().filter(a -> a.id().equals(id)).findFirst();
        }

        @Override
        public List<ProgressionIntegrityAction> findAwardActions(UUID experienceAwardId) {
            return actions.stream()
                    .filter(a -> a.experienceAwardId().equals(experienceAwardId))
                    .toList();
        }

        @Override
        public List<ProgressionIntegrityAction> findRequestedActions(UUID requestedBy) {
            return actions.stream()
                    .filter(a -> a.requestedBy().equals(requestedBy))
                    .toList();
        }

        List<ProgressionIntegrityAction> all() {
            return List.copyOf(actions);
        }
    }
}
