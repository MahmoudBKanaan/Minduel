package com.minduel.safety.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.safety.application.PairExclusionService.ExclusionResult;
import com.minduel.safety.application.PairExclusionService.SevereExclusionCommand;
import com.minduel.safety.domain.ModerationCase;
import com.minduel.safety.domain.ModerationCase.Priority;
import com.minduel.safety.domain.ModerationCaseRepository;
import com.minduel.safety.domain.PairExclusion;
import com.minduel.safety.domain.PairExclusionRepository;
import java.time.Clock;
import java.time.Duration;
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

@DisplayName("1381 PairExclusionService")
final class PairExclusionServiceTest {
    private static final Instant T0 = Instant.parse("2026-07-28T11:00:00Z");
    private static final Clock CLOCK = Clock.fixed(T0, ZoneOffset.UTC);

    private InMemoryExclusions exclusions;
    private InMemoryCases cases;
    private PairExclusionService service;
    private UUID caseId;
    private UUID accountA;
    private UUID accountB;

    @BeforeEach
    void setUp() {
        exclusions = new InMemoryExclusions();
        cases = new InMemoryCases();
        service = new PairExclusionService(exclusions, cases, CLOCK);
        accountA = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
        accountB = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
        ModerationCase opened = cases.open(ModerationCase.open(
                UUID.randomUUID(), UUID.randomUUID(), Priority.CRITICAL, T0, T0.plusSeconds(900)));
        caseId = opened.id();
    }

    @Test
    void createsSevereBidirectionalExclusionIndependentOfOrdinaryBlocks() {
        ExclusionResult result = service.createSevereExclusion(
                new SevereExclusionCommand(accountA, accountB, caseId, T0.plus(Duration.ofDays(30))),
                actor());

        assertFalse(result.alreadyActive());
        PairExclusion exclusion = result.exclusion();
        assertTrue(exclusion.active());
        assertEquals(caseId, exclusion.sourceCaseId());
        // Canonical order low < high
        assertTrue(exclusion.accountLow().compareTo(exclusion.accountHigh()) < 0);
        assertTrue(service.isPairExcluded(accountA, accountB, T0));
        assertTrue(service.isPairExcluded(accountB, accountA, T0)); // bidirectional
        assertTrue(service.isIndependentOfOrdinaryBlocks());
    }

    @Test
    void permanentAndDefaultSevereExclusions() {
        ExclusionResult permanent =
                service.createPermanentSevereExclusion(accountA, accountB, caseId, actor());
        assertTrue(permanent.exclusion().expiresAt() == null);

        // Idempotent when already active
        ExclusionResult again =
                service.createDefaultSevereExclusion(accountA, accountB, caseId, actor());
        assertTrue(again.alreadyActive());
        assertEquals(permanent.exclusion().id(), again.exclusion().id());
    }

    @Test
    void rejectsSameAccountAndUnknownCase() {
        assertThrows(
                IllegalArgumentException.class,
                () -> service.createSevereExclusion(
                        new SevereExclusionCommand(accountA, accountA, caseId, null), actor()));
        assertThrows(
                ObjectForbiddenException.class,
                () -> service.createSevereExclusion(
                        new SevereExclusionCommand(accountA, accountB, UUID.randomUUID(), null),
                        actor()));
    }

    private static ActorContext actor() {
        return new ActorContext(UUID.randomUUID(), Optional.of(UUID.randomUUID()), "test");
    }

    private static final class InMemoryExclusions implements PairExclusionRepository {
        private final Map<String, PairExclusion> active = new ConcurrentHashMap<>();
        private final List<PairExclusion> all = new ArrayList<>();

        @Override
        public PairExclusion record(PairExclusion exclusion) {
            all.add(exclusion);
            if (exclusion.active()) {
                active.put(key(exclusion.accountLow(), exclusion.accountHigh()), exclusion);
            }
            return exclusion;
        }

        @Override
        public Optional<PairExclusion> findById(UUID id) {
            return all.stream().filter(e -> e.id().equals(id)).findFirst();
        }

        @Override
        public Optional<PairExclusion> findActivePair(UUID accountLow, UUID accountHigh) {
            return Optional.ofNullable(active.get(key(accountLow, accountHigh)));
        }

        @Override
        public List<PairExclusion> findActiveForAccount(UUID accountId, Instant at) {
            return all.stream()
                    .filter(PairExclusion::active)
                    .filter(e -> e.accountLow().equals(accountId) || e.accountHigh().equals(accountId))
                    .toList();
        }

        @Override
        public List<PairExclusion> findSourceCaseExclusions(UUID sourceCaseId) {
            return List.of();
        }

        @Override
        public boolean deactivate(UUID id, Instant expectedCreatedAt) {
            return false;
        }

        private static String key(UUID low, UUID high) {
            return low + ":" + high;
        }
    }

    private static final class InMemoryCases implements ModerationCaseRepository {
        private final Map<UUID, ModerationCase> byId = new ConcurrentHashMap<>();

        @Override
        public ModerationCase open(ModerationCase moderationCase) {
            byId.put(moderationCase.id(), moderationCase);
            return moderationCase;
        }

        @Override
        public Optional<ModerationCase> findById(UUID id) {
            return Optional.ofNullable(byId.get(id));
        }

        @Override
        public Optional<ModerationCase> findByPrimaryReportId(UUID primaryReportId) {
            return Optional.empty();
        }

        @Override
        public List<ModerationCase> findQueue(String state, String priority) {
            return List.of();
        }

        @Override
        public List<ModerationCase> findAssignedCases(UUID assignedTo, String state) {
            return List.of();
        }

        @Override
        public boolean transition(
                UUID caseId,
                long expectedVersion,
                String expectedState,
                String nextState,
                String priority,
                UUID assignedTo,
                Instant dueAt,
                Instant closedAt) {
            return false;
        }
    }
}
