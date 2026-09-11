package com.minduel.consent.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.minduel.consent.domain.PolicyDocument;
import com.minduel.consent.domain.PolicyDocumentRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PublishPolicyServiceTest {
    private static final Instant NOW = Instant.parse("2026-07-26T12:00:00Z");

    @Test
    void publishesApprovedVersionAndMarksMandatoryMaterialChange() {
        PolicyDocumentRepository policies = mock(PolicyDocumentRepository.class);
        PolicySupersessionService supersession = mock(PolicySupersessionService.class);
        UUID creator = UUID.randomUUID();
        UUID approver = UUID.randomUUID();
        PolicyDocument draft = PolicyDocument.draft(UUID.randomUUID(), "TERMS", "2.1", "a".repeat(64), creator);
        PolicyDocument published = draft.submitForReview(approver).activate(NOW, NOW.plusSeconds(60));
        when(policies.findByTypeAndVersion("TERMS", "2.1")).thenReturn(Optional.of(draft), Optional.of(published));
        when(policies.approve(draft.id(), approver)).thenReturn(true);
        when(policies.publish(draft.id(), NOW, NOW.plusSeconds(60))).thenReturn(true);

        var service = new PublishPolicyService(policies, supersession, Clock.fixed(NOW, ZoneOffset.UTC));
        assertEquals(
                "PUBLISHED",
                service.publish("TERMS", "2.1", approver, NOW.plusSeconds(60), true)
                        .lifecycle());
        verify(supersession).markMaterialMandatoryChange(published);
    }

    @Test
    void rejectsSelfApproval() {
        PolicyDocumentRepository policies = mock(PolicyDocumentRepository.class);
        UUID creator = UUID.randomUUID();
        PolicyDocument draft = PolicyDocument.draft(UUID.randomUUID(), "TERMS", "2.1", "a".repeat(64), creator);
        when(policies.findByTypeAndVersion("TERMS", "2.1")).thenReturn(Optional.of(draft));
        var service = new PublishPolicyService(
                policies, mock(PolicySupersessionService.class), Clock.fixed(NOW, ZoneOffset.UTC));
        assertThrows(
                ObjectForbiddenException.class,
                () -> service.publish("TERMS", "2.1", creator, NOW.plusSeconds(60), true));
    }
}
