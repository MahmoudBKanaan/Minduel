package com.minduel.profile.application;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.profile.application.port.ProfileAuditPort;
import com.minduel.profile.application.port.ProfileIdempotencyPort;
import com.minduel.profile.domain.BlockEdge;
import com.minduel.profile.domain.BlockEdgeRepository;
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
import org.junit.jupiter.api.Test;

final class RemoveBlockUseCaseTest {
    private static final UUID CORRELATION_ID = UUID.fromString("018f6f5e-7b2c-7a41-8f6a-9d49f2d81cb0");
    private static final UUID OWNER = UUID.fromString("018f6f5e-7b2c-7a41-8f6a-9d49f2d81cb1");
    private static final Instant NOW = Instant.parse("2026-07-23T20:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private InMemoryBlocks blocks;
    private RecordingAudit audit;
    private RemoveBlockUseCase useCase;
    private UUID blockId;

    @BeforeEach
    void setUp() {
        blocks = new InMemoryBlocks();
        audit = new RecordingAudit();
        useCase = new RemoveBlockUseCase(blocks, audit, new InMemoryIdempotency(), CLOCK);
        BlockEdge edge = BlockEdge.createActive(
                UUID.randomUUID(), OWNER, UUID.randomUUID(), "BATTLE", UUID.randomUUID(), NOW.minusSeconds(30));
        blocks.create(edge);
        blockId = edge.id();
    }

    @Test
    void requiresAuthenticatedOwner() {
        ActorContext actor = new ActorContext(CORRELATION_ID, Optional.empty(), "127.0.0.1");
        assertThrows(AuthenticationFailureException.class, () -> useCase.remove(validCommand(), actor));
    }

    @Test
    void removesOwnedActiveBlockWithAudit() {
        DeleteBlockResult result = useCase.remove(validCommand(), ownerActor());
        assertTrue(result.removed());
        assertFalse(blocks.findById(blockId).orElseThrow().isActive());
        assertTrue(audit.actions.contains("block.remove"));
        assertEqualsExplicitConfirmation();
    }

    @Test
    void permitsNonDisclosingIdempotentAlreadyRemovedOutcome() {
        useCase.remove(validCommand(), ownerActor());
        DeleteBlockResult again = useCase.remove(
                new DeleteBlockCommand(blockId, "delete-block-key-02"), ownerActor());
        assertFalse(again.removed());
    }

    @Test
    void doesNotDiscloseForeignBlock() {
        UUID foreign = UUID.randomUUID();
        BlockEdge other = BlockEdge.createActive(
                UUID.randomUUID(), foreign, OWNER, "REPORT", UUID.randomUUID(), NOW);
        blocks.create(other);
        DeleteBlockResult result = useCase.remove(
                new DeleteBlockCommand(other.id(), "delete-block-key-03"), ownerActor());
        assertFalse(result.removed());
        assertTrue(blocks.findById(other.id()).orElseThrow().isActive());
        assertFalse(audit.actions.contains("block.remove"));
    }

    private void assertEqualsExplicitConfirmation() {
        assertTrue(audit.attributes.stream().anyMatch(m -> "true".equals(m.get("explicitConfirmation"))));
    }

    private DeleteBlockCommand validCommand() {
        return new DeleteBlockCommand(blockId, "delete-block-key-01");
    }

    private ActorContext ownerActor() {
        return new ActorContext(CORRELATION_ID, Optional.of(OWNER), "127.0.0.1");
    }

    static final class InMemoryBlocks implements BlockEdgeRepository {
        final Map<UUID, BlockEdge> byId = new ConcurrentHashMap<>();

        @Override
        public BlockEdge create(BlockEdge edge) {
            byId.put(edge.id(), edge);
            return edge;
        }

        @Override
        public Optional<BlockEdge> findById(UUID edgeId) {
            return Optional.ofNullable(byId.get(edgeId));
        }

        @Override
        public boolean existsActiveBetween(UUID firstAccountId, UUID secondAccountId) {
            return false;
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
            if (edge == null || !edge.blockerAccountId().equals(blockerAccountId) || !edge.isActive()) {
                return false;
            }
            byId.put(edgeId, edge.remove(blockerAccountId, removedAt));
            return true;
        }
    }

    static final class RecordingAudit implements ProfileAuditPort {
        final List<String> actions = new ArrayList<>();
        final List<Map<String, String>> attributes = new ArrayList<>();

        @Override
        public void record(
                UUID correlationId,
                UUID actorAccountId,
                String action,
                String resourceType,
                String resourceId,
                Map<String, String> attributes) {
            actions.add(action);
            this.attributes.add(attributes);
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
