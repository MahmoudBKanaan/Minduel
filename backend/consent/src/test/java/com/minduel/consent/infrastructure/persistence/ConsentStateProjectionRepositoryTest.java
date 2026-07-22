package com.minduel.consent.infrastructure.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.consent.domain.ConsentDecision;
import com.minduel.consent.domain.ConsentRecord;
import com.minduel.consent.domain.ConsentRecordRepository;
import com.minduel.consent.domain.PolicyType;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

final class ConsentStateProjectionRepositoryTest {
    private static final Instant T0 = Instant.parse("2026-07-22T10:00:00Z");
    private static final Instant T1 = Instant.parse("2026-07-22T11:00:00Z");
    private static final Instant T2 = Instant.parse("2026-07-22T12:00:00Z");

    private InMemoryConsents records;
    private ConsentStateProjectionRepository projection;
    private UUID accountId;

    @BeforeEach
    void setUp() {
        records = new InMemoryConsents();
        projection = new ConsentStateProjectionRepository(records);
        accountId = UUID.randomUUID();
    }

    @Test
    void resolvesLatestEffectivePerTypeWithoutMutatingHistory() {
        UUID acceptId = UUID.randomUUID();
        UUID withdrawId = UUID.randomUUID();
        records.record(consent(acceptId, "OPTIONAL_ANALYTICS", "ACCEPT", T0));
        records.record(consent(withdrawId, "OPTIONAL_ANALYTICS", "WITHDRAW", T1));
        records.record(consent(UUID.randomUUID(), "TERMS", "ACCEPT", T0));

        assertEquals(3, records.rows.size());

        ConsentDecision.Effective analytics =
                projection.findLatestEffective(accountId, PolicyType.OPTIONAL_ANALYTICS).orElseThrow();
        assertEquals(withdrawId, analytics.consentRecordId());
        assertEquals(ConsentDecision.WITHDRAW, analytics.decision());
        assertEquals(T1, analytics.effectiveAt());
        assertTrue(analytics.isWithdrawn());
        assertFalse(projection.isCurrentlyAccepted(accountId, PolicyType.OPTIONAL_ANALYTICS));

        ConsentDecision.Effective terms =
                projection.findLatestEffective(accountId, PolicyType.TERMS).orElseThrow();
        assertEquals(ConsentDecision.ACCEPT, terms.decision());
        assertTrue(projection.isCurrentlyAccepted(accountId, PolicyType.TERMS));

        // History unchanged after projection reads.
        assertEquals(3, records.rows.size());
        assertEquals(acceptId, records.rows.get(0).id());
        assertEquals(withdrawId, records.rows.get(1).id());
    }

    @Test
    void findAllLatestEffectiveOmitsTypesWithoutHistory() {
        records.record(consent(UUID.randomUUID(), "MATCHING_USE", "ACCEPT", T2));
        records.record(consent(UUID.randomUUID(), "PROFILING", "WITHDRAW", T1));

        Map<PolicyType, ConsentDecision.Effective> all = projection.findAllLatestEffective(accountId);
        assertEquals(2, all.size());
        assertTrue(all.containsKey(PolicyType.MATCHING_USE));
        assertTrue(all.containsKey(PolicyType.PROFILING));
        assertFalse(all.containsKey(PolicyType.TERMS));
        assertTrue(all.get(PolicyType.MATCHING_USE).isAccepted());
        assertTrue(all.get(PolicyType.PROFILING).isWithdrawn());
    }

    @Test
    void emptyWhenNoRecordsForType() {
        assertTrue(projection.findLatestEffective(accountId, PolicyType.MARKETING).isEmpty());
        assertFalse(projection.isCurrentlyAccepted(accountId, PolicyType.MARKETING));
        assertTrue(projection.findAllLatestEffective(accountId).isEmpty());
    }

    private ConsentRecord consent(UUID id, String type, String decision, Instant at) {
        return new ConsentRecord(
                id,
                accountId,
                type,
                Optional.empty(),
                decision,
                "en",
                at,
                "API",
                "{}");
    }

    static final class InMemoryConsents implements ConsentRecordRepository {
        final List<ConsentRecord> rows = new ArrayList<>();

        @Override
        public ConsentRecord record(ConsentRecord consent) {
            rows.add(consent);
            return consent;
        }

        @Override
        public Optional<ConsentRecord> findLatest(UUID accountId, String consentType) {
            return rows.stream()
                    .filter(r -> r.accountId().equals(accountId) && r.consentType().equals(consentType))
                    .reduce((a, b) -> a.recordedAt().isAfter(b.recordedAt()) ? a : b);
        }

        @Override
        public List<ConsentRecord> findHistory(UUID accountId, String consentType) {
            return rows.stream()
                    .filter(r -> r.accountId().equals(accountId) && r.consentType().equals(consentType))
                    .toList();
        }
    }
}
