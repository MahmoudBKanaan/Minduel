package com.minduel.privacy.infrastructure.persistence;

import com.minduel.privacy.domain.ProcessorOperation;
import com.minduel.privacy.domain.ProcessorOperationRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class ProcessorOperationRepositoryAdapter implements ProcessorOperationRepository {
    private final SpringDataProcessorOperationRepository operations;

    ProcessorOperationRepositoryAdapter(SpringDataProcessorOperationRepository operations) {
        this.operations = operations;
    }

    @Override
    @Transactional
    public ProcessorOperation record(ProcessorOperation operation) {
        return toDomain(operations.saveAndFlush(new ProcessorOperationEntity(
                operation.id(),
                operation.privacyRequestId(),
                operation.processorKey(),
                operation.operation(),
                operation.status(),
                operation.requestedAt(),
                operation.completedAt(),
                operation.evidenceRef())));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ProcessorOperation> findById(UUID id) {
        return operations.findById(id).map(ProcessorOperationRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ProcessorOperation> findByRequestProcessorOperation(
            UUID privacyRequestId, String processorKey, String operation) {
        return operations
                .findByPrivacyRequestIdAndProcessorKeyAndOperation(
                        privacyRequestId, processorKey, operation)
                .map(ProcessorOperationRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProcessorOperation> findByPrivacyRequest(UUID privacyRequestId) {
        return operations.findByPrivacyRequestIdOrderByRequestedAtAsc(privacyRequestId).stream()
                .map(ProcessorOperationRepositoryAdapter::toDomain)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProcessorOperation> findByStatus(String status) {
        return operations.findByStatusOrderByRequestedAtAsc(status).stream()
                .map(ProcessorOperationRepositoryAdapter::toDomain)
                .toList();
    }

    @Override
    @Transactional
    public boolean transition(
            UUID id,
            String expectedStatus,
            String nextStatus,
            Instant completedAt,
            String evidenceRef) {
        return operations.transitionIfCurrent(id, expectedStatus, nextStatus, completedAt, evidenceRef)
                == 1;
    }

    private static ProcessorOperation toDomain(ProcessorOperationEntity entity) {
        return new ProcessorOperation(
                entity.getId(),
                entity.getPrivacyRequestId(),
                entity.getProcessorKey(),
                entity.getOperation(),
                entity.getStatus(),
                entity.getRequestedAt(),
                entity.getCompletedAt(),
                entity.getEvidenceRef());
    }
}
