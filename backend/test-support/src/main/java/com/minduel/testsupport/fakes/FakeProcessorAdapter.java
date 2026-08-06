package com.minduel.testsupport.fakes;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

/**
 * Fake sub-processor / vendor adapter for privacy erasure and export fan-out (ticket 2170).
 *
 * <p>Records processor operations (delete/export confirmations) without calling real vendors.
 */
public final class FakeProcessorAdapter extends AbstractFakeAdapter {
    private final List<ProcessorOp> operations = Collections.synchronizedList(new ArrayList<>());

    public FakeProcessorAdapter() {
        super("fake-processor");
    }

    public ProcessorResult requestDeletion(String processorId, UUID accountId, String requestId) {
        Objects.requireNonNull(processorId, "processorId");
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(requestId, "requestId");
        enforceSuccessPath("requestDeletion");
        ProcessorOp op = new ProcessorOp(
                "DELETE", processorId.toLowerCase(Locale.ROOT), accountId, requestId, Instant.EPOCH, "ACCEPTED");
        operations.add(op);
        return new ProcessorResult(op.processorId(), op.requestId(), op.status());
    }

    public ProcessorResult requestExport(String processorId, UUID accountId, String requestId) {
        Objects.requireNonNull(processorId, "processorId");
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(requestId, "requestId");
        enforceSuccessPath("requestExport");
        ProcessorOp op = new ProcessorOp(
                "EXPORT", processorId.toLowerCase(Locale.ROOT), accountId, requestId, Instant.EPOCH, "ACCEPTED");
        operations.add(op);
        return new ProcessorResult(op.processorId(), op.requestId(), op.status());
    }

    public List<ProcessorOp> operations() {
        synchronized (operations) {
            return List.copyOf(operations);
        }
    }

    @Override
    protected void clearAdapterState() {
        operations.clear();
    }

    public record ProcessorOp(
            String type, String processorId, UUID accountId, String requestId, Instant at, String status) {
        public ProcessorOp {
            Objects.requireNonNull(type, "type");
            Objects.requireNonNull(processorId, "processorId");
            Objects.requireNonNull(accountId, "accountId");
            Objects.requireNonNull(requestId, "requestId");
            Objects.requireNonNull(at, "at");
            Objects.requireNonNull(status, "status");
        }
    }

    public record ProcessorResult(String processorId, String requestId, String status) {
        public ProcessorResult {
            Objects.requireNonNull(processorId, "processorId");
            Objects.requireNonNull(requestId, "requestId");
            Objects.requireNonNull(status, "status");
        }
    }
}
