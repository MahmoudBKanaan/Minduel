package com.minduel.profile;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.profile.application.ActorContext;
import com.minduel.profile.application.CreateBlockCommand;
import com.minduel.profile.application.CreateBlockResult;
import com.minduel.profile.application.CreateBlockUseCase;
import com.minduel.profile.application.PairEligibilityService;
import com.minduel.profile.application.PairEligibilityService.IneligibilityReason;
import com.minduel.profile.application.PairEligibilityService.Purpose;
import com.minduel.profile.application.StateConflictException;
import com.minduel.profile.application.port.ProfileIdempotencyPort;
import com.minduel.profile.application.port.SeverePairExclusionPort;
import com.minduel.profile.domain.BlockEdge;
import com.minduel.profile.domain.BlockEdgeRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Block integration: immediate create, idempotent duplicate, pending reservation invalidation, and
 * future pair exclusion for matching (KB BR-005).
 */
final class BlockIntegrationTest {
    private static final UUID CORRELATION = UUID.fromString("018f6f5e-7b2c-7a41-8f6a-9d49f2d81d02");
    private static final Instant NOW = Instant.parse("2026-07-24T15:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private InMemoryBlocks blocks;
    private AtomicInteger reservationInvalidations;
    private Set<String> severePairs;
    private CreateBlockUseCase createBlock;
    private PairEligibilityService pairEligibility;
    private UUID blocker;
    private UUID blocked;
    private UUID contextId;
    private ActorContext actor;

    @BeforeEach
    void setUp() {
        blocks = new InMemoryBlocks();
        reservationInvalidations = new AtomicInteger();
        severePairs = ConcurrentHashMap.newKeySet();
        blocker = UUID.randomUUID();
        blocked = UUID.randomUUID();
        contextId = UUID.randomUUID();
        actor = new ActorContext(CORRELATION, Optional.of(blocker), "203.0.113.20");
        createBlock = new CreateBlockUseCase(
                blocks,
                (accountId, type, ctx) -> true,
                (a, b) -> {
                    reservationInvalidations.incrementAndGet();
                    return 1;
                },
                (c, a, action, rt, rid, attrs) -> {},
                new InMemoryIdempotency(),
                CLOCK);
        SeverePairExclusionPort severe = (x, y, at) -> severePairs.contains(pairKey(x, y));
        pairEligibility = new PairEligibilityService(blocks, severe, CLOCK);
    }

    @Test
    void createsImmediateActiveBlockAndInvalidatesPendingReservation() {
        assertTrue(pairEligibility.isEligible(blocker, blocked, Purpose.MATCHING));

        CreateBlockResult result = createBlock.create(
                new CreateBlockCommand(
                        blocked, CreateBlockCommand.ContextType.BATTLE, contextId, "block-integration-key-01"),
                actor);

        assertTrue(result.active());
        assertEquals(1, blocks.rows.size());
        assertTrue(blocks.existsActiveBetween(blocker, blocked));
        assertEquals(1, reservationInvalidations.get());
        assertFalse(pairEligibility.isEligible(blocker, blocked, Purpose.DISCOVERY));
        assertEquals(
                IneligibilityReason.ACTIVE_BLOCK,
                pairEligibility
                        .evaluate(blocked, blocker, Purpose.RECOMMENDATION)
                        .reason()
                        .orElseThrow());
    }

    @Test
    void idempotentDuplicateCreateReplaysWithoutSecondEdgeOrInvalidation() {
        CreateBlockCommand command = new CreateBlockCommand(
                blocked, CreateBlockCommand.ContextType.REPORT, contextId, "block-idempotent-key-01");
        CreateBlockResult first = createBlock.create(command, actor);
        CreateBlockResult second = createBlock.create(command, actor);

        assertEquals(first.blockId(), second.blockId());
        assertEquals(1, blocks.rows.size());
        assertEquals(1, reservationInvalidations.get());
    }

    @Test
    void secondActiveBlockBetweenSamePairIsRejected() {
        createBlock.create(
                new CreateBlockCommand(
                        blocked, CreateBlockCommand.ContextType.HISTORY, contextId, "block-first-key-aaaa"),
                actor);
        assertThrows(
                StateConflictException.class,
                () -> createBlock.create(
                        new CreateBlockCommand(
                                blocked,
                                CreateBlockCommand.ContextType.BATTLE,
                                UUID.randomUUID(),
                                "block-second-key-bbbb"),
                        actor));
        assertEquals(1, blocks.rows.size());
    }

    @Test
    void futureSeverePairExclusionAlsoBlocksMatchingAfterBlockRemoved() {
        createBlock.create(
                new CreateBlockCommand(
                        blocked, CreateBlockCommand.ContextType.BATTLE, contextId, "block-then-exclude-01"),
                actor);
        // Simulate deliberate removal of the block edge.
        BlockEdge edge = blocks.rows.getFirst();
        blocks.byId.put(edge.id(), edge.remove(blocker, NOW.plusSeconds(1)));
        blocks.rows.clear();
        blocks.rows.add(blocks.byId.get(edge.id()));

        assertTrue(pairEligibility.isEligible(blocker, blocked, Purpose.MATCHING));

        // Future moderation severe exclusion continues to prevent pairing.
        severePairs.add(pairKey(blocker, blocked));
        assertFalse(pairEligibility.isEligible(blocker, blocked, Purpose.MATCHING));
        assertEquals(
                IneligibilityReason.SEVERE_PAIR_EXCLUSION,
                pairEligibility
                        .evaluate(blocker, blocked, Purpose.MATCHING)
                        .reason()
                        .orElseThrow());
    }

    private static String pairKey(UUID x, UUID y) {
        return x.compareTo(y) < 0 ? x + "|" + y : y + "|" + x;
    }

    static final class InMemoryBlocks implements BlockEdgeRepository {
        final List<BlockEdge> rows = new ArrayList<>();
        final Map<UUID, BlockEdge> byId = new ConcurrentHashMap<>();

        @Override
        public BlockEdge create(BlockEdge edge) {
            rows.add(edge);
            byId.put(edge.id(), edge);
            return edge;
        }

        @Override
        public Optional<BlockEdge> findById(UUID edgeId) {
            return Optional.ofNullable(byId.get(edgeId));
        }

        @Override
        public boolean existsActiveBetween(UUID firstAccountId, UUID secondAccountId) {
            return byId.values().stream()
                    .filter(BlockEdge::isActive)
                    .anyMatch(e -> (e.blockerAccountId().equals(firstAccountId)
                                    && e.blockedAccountId().equals(secondAccountId))
                            || (e.blockerAccountId().equals(secondAccountId)
                                    && e.blockedAccountId().equals(firstAccountId)));
        }

        @Override
        public List<BlockEdge> findActiveBlockedBy(UUID blockerAccountId) {
            return byId.values().stream()
                    .filter(e -> e.isActive() && e.blockerAccountId().equals(blockerAccountId))
                    .toList();
        }

        @Override
        public boolean removeOwnedActive(UUID edgeId, UUID blockerAccountId, Instant removedAt) {
            BlockEdge edge = byId.get(edgeId);
            if (edge == null || !edge.isActive()) {
                return false;
            }
            BlockEdge removed = edge.remove(blockerAccountId, removedAt);
            byId.put(edgeId, removed);
            return true;
        }
    }

    static final class InMemoryIdempotency implements ProfileIdempotencyPort {
        final Map<String, Object> store = new ConcurrentHashMap<>();

        @Override
        public <T> Optional<T> find(UUID accountId, String operation, String idempotencyKey, Class<T> type) {
            Object value = store.get(accountId + ":" + operation + ":" + idempotencyKey);
            return type.isInstance(value) ? Optional.of(type.cast(value)) : Optional.empty();
        }

        @Override
        public void store(UUID accountId, String operation, String idempotencyKey, Object result) {
            store.put(accountId + ":" + operation + ":" + idempotencyKey, result);
        }
    }
}
