package com.minduel.privacy.infrastructure.persistence;

import com.minduel.privacy.domain.DeletionTombstone;
import com.minduel.privacy.domain.DeletionTombstoneRepository;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class DeletionTombstoneRepositoryAdapter implements DeletionTombstoneRepository {
    private final SpringDataDeletionTombstoneRepository tombstones;

    DeletionTombstoneRepositoryAdapter(SpringDataDeletionTombstoneRepository tombstones) {
        this.tombstones = tombstones;
    }

    @Override
    @Transactional
    public DeletionTombstone record(DeletionTombstone tombstone) {
        return toDomain(tombstones.saveAndFlush(new DeletionTombstoneEntity(
                tombstone.id(),
                tombstone.accountHash(),
                tombstone.sourceRequestId(),
                tombstone.createdAt(),
                tombstone.expiresAt(),
                tombstone.reason())));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<DeletionTombstone> findById(UUID id) {
        return tombstones.findById(id).map(DeletionTombstoneRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<DeletionTombstone> findByAccountHash(byte[] accountHash) {
        return tombstones.findByAccountHash(accountHash).map(DeletionTombstoneRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<DeletionTombstone> findBySourceRequestId(UUID sourceRequestId) {
        return tombstones.findBySourceRequestId(sourceRequestId).map(DeletionTombstoneRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<DeletionTombstone> findExpiringOnOrBefore(Instant at) {
        return tombstones.findExpiringOnOrBefore(at).stream()
                .map(DeletionTombstoneRepositoryAdapter::toDomain)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<DeletionTombstone> findActiveAt(Instant at) {
        return tombstones.findActiveAt(at).stream()
                .map(DeletionTombstoneRepositoryAdapter::toDomain)
                .toList();
    }

    @Override
    @Transactional
    public boolean assignExpiry(UUID id, Instant expiresAt) {
        return tombstones.assignExpiryIfUnset(id, expiresAt) == 1;
    }

    private static DeletionTombstone toDomain(DeletionTombstoneEntity entity) {
        return new DeletionTombstone(
                Objects.requireNonNull(entity.getId(), "id"),
                entity.getAccountHash(),
                entity.getSourceRequestId(),
                entity.getCreatedAt(),
                entity.getExpiresAt(),
                entity.getReason());
    }
}
