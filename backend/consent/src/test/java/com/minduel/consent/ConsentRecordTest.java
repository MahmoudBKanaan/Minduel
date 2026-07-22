package com.minduel.consent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.consent.domain.ConsentDecision;
import com.minduel.consent.domain.ConsentRecord;
import com.minduel.consent.domain.ConsentRecordRepository;
import com.minduel.consent.domain.PolicyType;
import com.minduel.consent.infrastructure.persistence.ConsentStateProjectionRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Accept, withdraw, reaccept and immutable append-only consent history. */
final class ConsentRecordTest {
    private static final Instant T0 = Instant.parse("2026-07-22T18:00:00Z");
    private static final Instant T1 = Instant.parse("2026-07-22T18:10:00Z");
    private static final Instant T2 = Instant.parse("2026-07-22T18:20:00Z");

    private InMemoryConsents history;
    private ConsentStateProjectionRepository projection;
    private UUID accountId;
    private UUID policyDocId;

    @BeforeEach
    void setUp() {
        history = new InMemoryConsents();
        projection = new ConsentStateProjectionRepository(history);
        accountId = UUID.randomUUID();
        policyDocId = UUID.randomUUID();
    }

    @Test
    void acceptWithdrawAndReacceptAppendImmutableHistory() {
        ConsentRecord accept = record("ACCEPT", T0);
        ConsentRecord withdraw = record("WITHDRAW", T1);
        ConsentRecord reaccept = record("ACCEPT", T2);

        assertEquals(3, history.rows.size());
        assertEquals(accept.id(), history.rows.get(0).id());
        assertEquals(withdraw.id(), history.rows.get(1).id());
        assertEquals(reaccept.id(), history.rows.get(2).id());

        // Prior rows unchanged (immutability of history).
        assertEquals("ACCEPT", history.rows.get(0).decision());
        assertEquals("WITHDRAW", history.rows.get(1).decision());
        assertEquals(T0, history.rows.get(0).recordedAt());

        ConsentDecision.Effective effective = projection
                .findLatestEffective(accountId, PolicyType.MATCHING_USE)
                .orElseThrow();
        assertEquals(reaccept.id(), effective.consentRecordId());
        assertTrue(effective.isAccepted());
        assertEquals(T2, effective.effectiveAt());

        List<ConsentRecord> full = history.findHistory(accountId, "MATCHING_USE");
        assertEquals(3, full.size());
        assertNotEquals(full.get(0).id(), full.get(1).id());
    }

    @Test
    void domainRejectsInvalidDecisionAndNormalisesType() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new ConsentRecord(
                        UUID.randomUUID(),
                        accountId,
                        "MATCHING_USE",
                        Optional.of(policyDocId),
                        "MAYBE",
                        "en",
                        T0,
                        "API",
                        "{}"));
        ConsentRecord record = new ConsentRecord(
                UUID.randomUUID(),
                accountId,
                "matching_use",
                Optional.of(policyDocId),
                "accept",
                "ar",
                T0,
                "API",
                "{}");
        assertEquals("MATCHING_USE", record.consentType());
        assertEquals("ACCEPT", record.decision());
        assertEquals(ConsentDecision.ACCEPT, record.consentDecision());
        assertTrue(record.asEffective().isAccepted());
    }

    @Test
    void withdrawIsLatestUntilReaccept() {
        record("ACCEPT", T0);
        record("WITHDRAW", T1);
        assertFalse(projection.isCurrentlyAccepted(accountId, PolicyType.MATCHING_USE));
        assertTrue(projection
                .findLatestEffective(accountId, PolicyType.MATCHING_USE)
                .orElseThrow()
                .isWithdrawn());
        record("ACCEPT", T2);
        assertTrue(projection.isCurrentlyAccepted(accountId, PolicyType.MATCHING_USE));
    }

    private ConsentRecord record(String decision, Instant at) {
        ConsentRecord row = new ConsentRecord(
                UUID.randomUUID(),
                accountId,
                "MATCHING_USE",
                Optional.of(policyDocId),
                decision,
                "en",
                at,
                "API",
                "{\"screen\":\"privacy\"}");
        return history.record(row);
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
                    .filter(r ->
                            r.accountId().equals(accountId) && r.consentType().equals(consentType))
                    .reduce((a, b) -> a.recordedAt().isAfter(b.recordedAt()) ? a : b);
        }

        @Override
        public List<ConsentRecord> findHistory(UUID accountId, String consentType) {
            return rows.stream()
                    .filter(r ->
                            r.accountId().equals(accountId) && r.consentType().equals(consentType))
                    .toList();
        }
    }
}
