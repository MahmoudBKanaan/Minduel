package com.minduel.privacy.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProcessorOperationRepository {
    ProcessorOperation record(ProcessorOperation operation);

    Optional<ProcessorOperation> findById(UUID id);

    Optional<ProcessorOperation> findByRequestProcessorOperation(
            UUID privacyRequestId, String processorKey, String operation);

    List<ProcessorOperation> findByPrivacyRequest(UUID privacyRequestId);

    List<ProcessorOperation> findByStatus(String status);

    /**
     * Conditionally advances status when the current status matches. Returns true only when one row
     * was updated (optimistic single-writer semantics).
     */
    boolean transition(
            UUID id,
            String expectedStatus,
            String nextStatus,
            Instant completedAt,
            String evidenceRef);
}
