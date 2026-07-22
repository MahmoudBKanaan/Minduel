package com.minduel.profile.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.profile.application.PairEligibilityService.IneligibilityReason;
import com.minduel.profile.application.PairEligibilityService.Purpose;
import com.minduel.profile.application.port.SeverePairExclusionPort;
import com.minduel.profile.domain.BlockEdge;
import com.minduel.profile.domain.BlockEdgeRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

final class PairEligibilityServiceTest {
    private static final Instant NOW = Instant.parse("2026-07-24T10:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private InMemoryBlocks blocks;
    private Set<String> severePairs;
    private PairEligibilityService service;
    private UUID a;
    private UUID b;

    @BeforeEach
    void setUp() {
        blocks = new InMemoryBlocks();
        severePairs = ConcurrentHashMap.newKeySet();
        SeverePairExclusionPort severe = (x, y, at) -> severePairs.contains(key(x, y));
        service = new PairEligibilityService(blocks, severe, CLOCK);
        a = UUID.randomUUID();
        b = UUID.randomUUID();
    }

    @Test
    void allowsUnrelatedPairForAllPurposes() {
        for (Purpose purpose : Purpose.values()) {
            assertTrue(service.isEligible(a, b, purpose));
            assertTrue(service.evaluate(a, b, purpose).eligible());
        }
    }

    @Test
    void rejectsEitherDirectionActiveBlockBeforeDiscoveryRecommendationMatching() {
        blocks.create(BlockEdge.createActive(UUID.randomUUID(), a, b, "BATTLE", UUID.randomUUID(), NOW));
        for (Purpose purpose : Purpose.values()) {
            var result = service.evaluate(a, b, purpose);
            assertFalse(result.eligible());
            assertEquals(IneligibilityReason.ACTIVE_BLOCK, result.reason().orElseThrow());
            // Opposite orientation still blocked via existsActiveBetween.
            assertFalse(service.isEligible(b, a, purpose));
            assertThrows(ObjectForbiddenException.class, () -> service.requireEligible(a, b, purpose));
        }
    }

    @Test
    void rejectsSeverePairExclusion() {
        severePairs.add(key(a, b));
        for (Purpose purpose : Purpose.values()) {
            var result = service.evaluate(a, b, purpose);
            assertFalse(result.eligible());
            assertEquals(
                    IneligibilityReason.SEVERE_PAIR_EXCLUSION, result.reason().orElseThrow());
        }
    }

    @Test
    void rejectsSameAccount() {
        var result = service.evaluate(a, a, Purpose.MATCHING);
        assertFalse(result.eligible());
        assertEquals(IneligibilityReason.SAME_ACCOUNT, result.reason().orElseThrow());
    }

    @Test
    void blockTakesPrecedenceWhenBothBlockAndExclusionPresent() {
        blocks.create(BlockEdge.createActive(UUID.randomUUID(), b, a, "REPORT", null, NOW));
        severePairs.add(key(a, b));
        assertEquals(
                IneligibilityReason.ACTIVE_BLOCK,
                service.evaluate(a, b, Purpose.DISCOVERY).reason().orElseThrow());
    }

    private static String key(UUID x, UUID y) {
        return x.compareTo(y) < 0 ? x + "|" + y : y + "|" + x;
    }

    static final class InMemoryBlocks implements BlockEdgeRepository {
        final List<BlockEdge> rows = new ArrayList<>();

        @Override
        public BlockEdge create(BlockEdge edge) {
            rows.add(edge);
            return edge;
        }

        @Override
        public Optional<BlockEdge> findById(UUID edgeId) {
            return rows.stream().filter(e -> e.id().equals(edgeId)).findFirst();
        }

        @Override
        public boolean existsActiveBetween(UUID firstAccountId, UUID secondAccountId) {
            return rows.stream()
                    .filter(BlockEdge::isActive)
                    .anyMatch(e -> (e.blockerAccountId().equals(firstAccountId)
                                    && e.blockedAccountId().equals(secondAccountId))
                            || (e.blockerAccountId().equals(secondAccountId)
                                    && e.blockedAccountId().equals(firstAccountId)));
        }

        @Override
        public List<BlockEdge> findActiveBlockedBy(UUID blockerAccountId) {
            return List.of();
        }

        @Override
        public boolean removeOwnedActive(UUID edgeId, UUID blockerAccountId, Instant removedAt) {
            return false;
        }
    }
}
