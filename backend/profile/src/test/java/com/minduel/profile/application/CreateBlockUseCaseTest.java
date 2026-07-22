package com.minduel.profile.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

final class CreateBlockUseCaseTest {
    private static final UUID ACTOR_ID = UUID.fromString("018f6f5e-7b2c-7a41-8f6a-9d49f2d81c90");
    private static final UUID CORRELATION_ID = UUID.fromString("018f6f5e-7b2c-7a41-8f6a-9d49f2d81c91");
    private static final Instant NOW = Instant.parse("2026-07-23T19:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private InMemoryBlocks blocks;
    private AtomicInteger invalidations;
    private RecordingAudit audit;
    private CreateBlockUseCase useCase;
    private boolean authorised = true;

    @BeforeEach
    void setUp() {
        blocks = new InMemoryBlocks();
        invalidations = new AtomicInteger();
        audit = new RecordingAudit();
        useCase = new CreateBlockUseCase(
                blocks,
                (actor, type, contextId) -> authorised,
                (a, b) -> {
                    invalidations.incrementAndGet();
                    return 1;
                },
                audit,
                new InMemoryIdempotency(),
                CLOCK);
    }

    @Test
    void rejectsSelfBlock() {
        CreateBlockCommand command = new CreateBlockCommand(
                ACTOR_ID, CreateBlockCommand.ContextType.HISTORY, UUID.randomUUID(), "create-block-key-01");
        assertThrows(IllegalArgumentException.class, () -> useCase.create(command, authenticatedActor()));
    }

    @Test
    void requiresAuthenticatedOwner() {
        ActorContext actor = new ActorContext(CORRELATION_ID, Optional.empty(), "127.0.0.1");
        assertThrows(AuthenticationFailureException.class, () -> useCase.create(validCommand(), actor));
    }

    @Test
    void createsActiveBlockImmediatelyAndInvalidatesPairReservation() {
        CreateBlockResult result = useCase.create(validCommand(), authenticatedActor());
        assertTrue(result.active());
        assertEquals(1, blocks.rows.size());
        assertEquals(1, invalidations.get());
        assertTrue(audit.actions.contains("block.create"));
        assertTrue(blocks.existsActiveBetween(ACTOR_ID, blocks.rows.getFirst().blockedAccountId()));
    }

    @Test
    void rejectsUnauthorisedContext() {
        authorised = false;
        assertThrows(ObjectForbiddenException.class, () -> useCase.create(validCommand(), authenticatedActor()));
        assertTrue(blocks.rows.isEmpty());
        assertEquals(0, invalidations.get());
    }

    @Test
    void rejectsDuplicateActiveBlockBetweenPair() {
        useCase.create(validCommand(), authenticatedActor());
        assertThrows(
                StateConflictException.class,
                () -> useCase.create(
                        new CreateBlockCommand(
                                blocks.rows.getFirst().blockedAccountId(),
                                CreateBlockCommand.ContextType.BATTLE,
                                UUID.randomUUID(),
                                "create-block-key-02"),
                        authenticatedActor()));
    }

    private static CreateBlockCommand validCommand() {
        return new CreateBlockCommand(
                UUID.randomUUID(),
                CreateBlockCommand.ContextType.BATTLE,
                UUID.randomUUID(),
                "create-block-key-01");
    }

    private static ActorContext authenticatedActor() {
        return new ActorContext(CORRELATION_ID, Optional.of(ACTOR_ID), "127.0.0.1");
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
            return rows.stream()
                    .filter(e -> e.isActive() && e.blockerAccountId().equals(blockerAccountId))
                    .toList();
        }

        @Override
        public boolean removeOwnedActive(UUID edgeId, UUID blockerAccountId, Instant removedAt) {
            return false;
        }
    }

    static final class RecordingAudit implements ProfileAuditPort {
        final List<String> actions = new ArrayList<>();

        @Override
        public void record(
                UUID correlationId,
                UUID actorAccountId,
                String action,
                String resourceType,
                String resourceId,
                Map<String, String> attributes) {
            actions.add(action);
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
