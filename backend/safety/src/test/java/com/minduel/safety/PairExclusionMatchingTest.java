package com.minduel.safety;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.safety.application.ActorContext;
import com.minduel.safety.application.MatchingPath;
import com.minduel.safety.application.PairExclusionService;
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
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * Ticket 1399: severe pair exclusion blocks every matching path (KB BR-005 / matching eligibility).
 */
@DisplayName("1399 PairExclusionMatching")
final class PairExclusionMatchingTest {
    private static final Instant T0 = Instant.parse("2026-07-28T21:00:00Z");
    private static final Clock CLOCK = Clock.fixed(T0, ZoneOffset.UTC);

    private InMemoryExclusions exclusions;
    private PairExclusionService service;
    private UUID caseId;
    private UUID accountA;
    private UUID accountB;
    private UUID accountC;

    @BeforeEach
    void setUp() {
        exclusions = new InMemoryExclusions();
        InMemoryCases cases = new InMemoryCases();
        service = new PairExclusionService(exclusions, cases, CLOCK);
        accountA = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
        accountB = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
        accountC = UUID.fromString("cccccccc-cccc-cccc-cccc-cccccccccccc");
        ModerationCase opened = cases.open(ModerationCase.open(
                UUID.randomUUID(), UUID.randomUUID(), Priority.CRITICAL, T0, T0.plusSeconds(900)));
        caseId = opened.id();
    }

    @Test
    void withoutExclusionNoMatchingPathIsBlocked() {
        for (MatchingPath path : MatchingPath.values()) {
            assertFalse(service.blocksMatchingPath(accountA, accountB, T0, path), path.name());
        }
        assertFalse(service.blocksEveryMatchingPath(accountA, accountB, T0));
        assertFalse(service.isPairExcluded(accountA, accountB, T0));
    }

    @Test
    void severeExclusionBlocksEveryMatchingPathBidirectionally() {
        service.createSevereExclusion(
                new SevereExclusionCommand(accountA, accountB, caseId, T0.plus(Duration.ofDays(30))),
                actor());

        assertTrue(service.blocksEveryMatchingPath(accountA, accountB, T0));
        assertTrue(service.blocksEveryMatchingPath(accountB, accountA, T0));

        Set<MatchingPath> blocked = EnumSet.noneOf(MatchingPath.class);
        for (MatchingPath path : MatchingPath.values()) {
            if (service.blocksMatchingPath(accountA, accountB, T0, path)) {
                blocked.add(path);
            }
        }
        assertEquals(EnumSet.allOf(MatchingPath.class), blocked);
    }

    @ParameterizedTest
    @EnumSource(MatchingPath.class)
    void eachMatchingPathIsBlockedWhenPairIsSeverelyExcluded(MatchingPath path) {
        service.createPermanentSevereExclusion(accountA, accountB, caseId, actor());
        assertTrue(service.blocksMatchingPath(accountA, accountB, T0, path));
        assertTrue(service.blocksMatchingPath(accountB, accountA, T0, path));
        // Unrelated third party still eligible against A
        assertFalse(service.blocksMatchingPath(accountA, accountC, T0, path));
    }

    @Test
    void expiredExclusionStopsBlockingMatchingPaths() {
        Instant expires = T0.plus(Duration.ofHours(1));
        service.createSevereExclusion(
                new SevereExclusionCommand(accountA, accountB, caseId, expires), actor());

        assertTrue(service.blocksEveryMatchingPath(accountA, accountB, T0));
        Instant afterExpiry = expires.plusSeconds(1);
        // Active-at filter: expired pairs are not excluded
        assertFalse(service.isPairExcluded(accountA, accountB, afterExpiry));
        assertFalse(service.blocksEveryMatchingPath(accountA, accountB, afterExpiry));
    }

    @Test
    void ordinaryBlocksRemainIndependentOfSeverePairExclusionService() {
        assertTrue(service.isIndependentOfOrdinaryBlocks());
        // Creating severe exclusion does not change independence flag
        service.createDefaultSevereExclusion(accountA, accountB, caseId, actor());
        assertTrue(service.isIndependentOfOrdinaryBlocks());
        assertTrue(service.isPairExcluded(accountA, accountB, T0));
    }

    @Test
    void inactiveRecordedExclusionDoesNotBlockMatching() {
        // Direct repository write of inactive exclusion (e.g. after deactivate)
        exclusions.record(PairExclusion.ordered(
                UUID.randomUUID(), accountA, accountB, caseId, false, T0, null));
        assertFalse(service.isPairExcluded(accountA, accountB, T0));
        assertFalse(service.blocksEveryMatchingPath(accountA, accountB, T0));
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
                    .filter(e -> e.expiresAt() == null || !e.expiresAt().isBefore(at))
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
