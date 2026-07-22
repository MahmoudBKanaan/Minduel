package com.minduel.profile.infrastructure.persistence;

import com.minduel.profile.domain.BlockEdge;
import com.minduel.profile.domain.BlockEdgeRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class BlockEdgeRepositoryAdapter implements BlockEdgeRepository {
    private final SpringDataBlockEdgeRepository edges;

    BlockEdgeRepositoryAdapter(SpringDataBlockEdgeRepository edges) {
        this.edges = edges;
    }

    @Override
    @Transactional
    public BlockEdge create(BlockEdge edge) {
        return toDomain(edges.saveAndFlush(new BlockEdgeEntity(
                edge.id(),
                edge.blockerAccountId(),
                edge.blockedAccountId(),
                edge.contextType(),
                edge.contextId(),
                edge.createdAt(),
                edge.removedAt())));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<BlockEdge> findById(UUID edgeId) {
        return edges.findById(edgeId).map(BlockEdgeRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean existsActiveBetween(UUID firstAccountId, UUID secondAccountId) {
        return edges.existsActiveBetween(firstAccountId, secondAccountId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<BlockEdge> findActiveBlockedBy(UUID blockerAccountId) {
        return edges.findByBlockerAccountIdAndRemovedAtIsNullOrderByCreatedAtDesc(blockerAccountId).stream()
                .map(BlockEdgeRepositoryAdapter::toDomain)
                .toList();
    }

    @Override
    @Transactional
    public boolean removeOwnedActive(UUID edgeId, UUID blockerAccountId, Instant removedAt) {
        return edges.removeOwnedActive(edgeId, blockerAccountId, removedAt) == 1;
    }

    private static BlockEdge toDomain(BlockEdgeEntity entity) {
        return new BlockEdge(
                entity.getId(),
                entity.getBlockerAccountId(),
                entity.getBlockedAccountId(),
                entity.getContextType(),
                entity.getContextId(),
                entity.getCreatedAt(),
                entity.getRemovedAt());
    }
}
