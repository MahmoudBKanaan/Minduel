package com.minduel.consent.infrastructure.persistence;

import com.minduel.consent.domain.ConsentDecision;
import com.minduel.consent.domain.ConsentRecord;
import com.minduel.consent.domain.ConsentRecordRepository;
import com.minduel.consent.domain.PolicyType;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * Read-model projection over append-only consent history: resolves the latest effective consent per
 * type without mutating history (KB consent evidence / effective state).
 */
@Repository
public class ConsentStateProjectionRepository {
    private final ConsentRecordRepository records;

    public ConsentStateProjectionRepository(ConsentRecordRepository records) {
        this.records = Objects.requireNonNull(records, "records");
    }

    /**
     * Latest effective decision for one policy/consent type, or empty when no history exists.
     * History rows are never updated or deleted.
     */
    @Transactional(readOnly = true)
    public Optional<ConsentDecision.Effective> findLatestEffective(UUID accountId, PolicyType policyType) {
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(policyType, "policyType");
        return records.findLatest(accountId, policyType.name()).map(ConsentDecision.Effective::fromRecord);
    }

    /**
     * Latest effective decision for every {@link PolicyType} that has at least one record for the
     * account. Types without history are omitted (not invented).
     */
    @Transactional(readOnly = true)
    public Map<PolicyType, ConsentDecision.Effective> findAllLatestEffective(UUID accountId) {
        Objects.requireNonNull(accountId, "accountId");
        EnumMap<PolicyType, ConsentDecision.Effective> projection = new EnumMap<>(PolicyType.class);
        for (PolicyType type : PolicyType.values()) {
            findLatestEffective(accountId, type).ifPresent(effective -> projection.put(type, effective));
        }
        return Map.copyOf(projection);
    }

    /** Whether the latest effective decision for the type is ACCEPT. */
    @Transactional(readOnly = true)
    public boolean isCurrentlyAccepted(UUID accountId, PolicyType policyType) {
        return findLatestEffective(accountId, policyType)
                .map(ConsentDecision.Effective::isAccepted)
                .orElse(false);
    }

    /**
     * Exposes the raw latest record for advanced callers; still read-only and does not mutate
     * history.
     */
    @Transactional(readOnly = true)
    public Optional<ConsentRecord> findLatestRecord(UUID accountId, PolicyType policyType) {
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(policyType, "policyType");
        return records.findLatest(accountId, policyType.name());
    }
}
