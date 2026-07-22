package com.minduel.consent.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.EnumSet;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

final class ConsentDecisionTest {

    private static final Instant NOW = Instant.parse("2026-07-21T16:00:00Z");

    @Test
    void definesAcceptAndWithdrawOnly() {
        assertEquals(EnumSet.of(ConsentDecision.ACCEPT, ConsentDecision.WITHDRAW), EnumSet.allOf(ConsentDecision.class));
        assertTrue(ConsentDecision.ACCEPT.isAcceptance());
        assertFalse(ConsentDecision.ACCEPT.isWithdrawal());
        assertTrue(ConsentDecision.WITHDRAW.isWithdrawal());
    }

    @Test
    void parseRejectsUnknownDecisions() {
        assertEquals(ConsentDecision.ACCEPT, ConsentDecision.parse("accept"));
        assertEquals(ConsentDecision.WITHDRAW, ConsentDecision.parse("WITHDRAW"));
        assertThrows(IllegalArgumentException.class, () -> ConsentDecision.parse("MAYBE"));
        assertTrue(ConsentDecision.tryParse("ACCEPT").isPresent());
        assertTrue(ConsentDecision.tryParse("revoke").isEmpty());
    }

    @Test
    void effectiveSnapshotIsImmutableProjectionOfRecord() {
        UUID id = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        ConsentRecord record = new ConsentRecord(
                id,
                accountId,
                "OPTIONAL_ANALYTICS",
                Optional.empty(),
                "ACCEPT",
                "en",
                NOW,
                "ANDROID",
                "{}");

        ConsentDecision.Effective effective = ConsentDecision.Effective.fromRecord(record);
        assertEquals(id, effective.consentRecordId());
        assertEquals(accountId, effective.accountId());
        assertEquals(PolicyType.OPTIONAL_ANALYTICS, effective.policyType());
        assertEquals(ConsentDecision.ACCEPT, effective.decision());
        assertEquals(NOW, effective.effectiveAt());
        assertTrue(effective.isAccepted());
        assertFalse(effective.isWithdrawn());
        assertEquals(effective, record.asEffective());
    }

    @Test
    void consentRecordNormalisesDecisionAndPolicyType() {
        ConsentRecord withdrawn = new ConsentRecord(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "matching_use",
                Optional.empty(),
                "withdraw",
                "ar",
                NOW,
                "IOS",
                "{}");
        assertEquals("MATCHING_USE", withdrawn.consentType());
        assertEquals("WITHDRAW", withdrawn.decision());
        assertEquals(ConsentDecision.WITHDRAW, withdrawn.consentDecision());
        assertTrue(withdrawn.asEffective().isWithdrawn());
    }
}
