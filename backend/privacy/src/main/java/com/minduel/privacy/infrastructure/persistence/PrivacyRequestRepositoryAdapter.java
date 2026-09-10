package com.minduel.privacy.infrastructure.persistence;

import com.minduel.privacy.domain.PrivacyRequest;
import com.minduel.privacy.domain.PrivacyRequestRepository;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class PrivacyRequestRepositoryAdapter implements PrivacyRequestRepository {
    private final SpringDataPrivacyRequestRepository requests;

    PrivacyRequestRepositoryAdapter(SpringDataPrivacyRequestRepository requests) {
        this.requests = requests;
    }

    @Override
    @Transactional
    public PrivacyRequest submit(PrivacyRequest request) {
        return toDomain(requests.saveAndFlush(new PrivacyRequestEntity(
                request.id(),
                request.accountId(),
                request.type(),
                request.status(),
                request.requestedAt(),
                request.dueAt(),
                request.completedAt(),
                request.exportObjectKey(),
                request.expiresAt(),
                request.retainedScope(),
                request.version())));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<PrivacyRequest> findById(UUID id) {
        return requests.findById(id).map(PrivacyRequestRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<PrivacyRequest> findAccountRequests(UUID accountId) {
        return requests.findByAccountIdOrderByRequestedAtDesc(accountId).stream()
                .map(PrivacyRequestRepositoryAdapter::toDomain)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<PrivacyRequest> findActiveDeletion(UUID accountId) {
        return requests.findActiveDeletion(accountId).map(PrivacyRequestRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<PrivacyRequest> findDueQueue(String status, Instant dueBefore) {
        return requests.findByStatusAndDueAtLessThanEqualOrderByDueAtAsc(status, dueBefore).stream()
                .map(PrivacyRequestRepositoryAdapter::toDomain)
                .toList();
    }

    @Override
    @Transactional
    public boolean transition(
            UUID id,
            long expectedVersion,
            String expectedStatus,
            String nextStatus,
            Instant completedAt,
            String exportObjectKey,
            Instant expiresAt,
            List<String> retainedScope) {
        return requests.transitionIfCurrent(
                        id,
                        expectedVersion,
                        expectedStatus,
                        nextStatus,
                        completedAt,
                        exportObjectKey,
                        expiresAt,
                        toJsonArray(retainedScope))
                == 1;
    }

    private static PrivacyRequest toDomain(PrivacyRequestEntity entity) {
        return new PrivacyRequest(
                Objects.requireNonNull(entity.getId(), "id"),
                entity.getAccountId(),
                entity.getType(),
                entity.getStatus(),
                entity.getRequestedAt(),
                entity.getDueAt(),
                entity.getCompletedAt(),
                entity.getExportObjectKey(),
                entity.getExpiresAt(),
                entity.getRetainedScope(),
                entity.getVersion());
    }

    private static String toJsonArray(List<String> retainedScope) {
        if (retainedScope == null) {
            return "[]";
        }
        return retainedScope.stream()
                .map(value -> "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\"")
                .collect(Collectors.joining(",", "[", "]"));
    }
}
