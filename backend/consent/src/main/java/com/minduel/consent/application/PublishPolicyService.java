package com.minduel.consent.application;

import com.minduel.consent.domain.PolicyDocument;
import com.minduel.consent.domain.PolicyDocumentRepository;
import com.minduel.consent.domain.PolicyType;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Two-person publication of an immutable, versioned legal policy. */
@Service
public class PublishPolicyService {
    private final PolicyDocumentRepository policies;
    private final PolicySupersessionService supersession;
    private final Clock clock;

    public PublishPolicyService(
            PolicyDocumentRepository policies, PolicySupersessionService supersession, Clock clock) {
        this.policies = Objects.requireNonNull(policies, "policies");
        this.supersession = Objects.requireNonNull(supersession, "supersession");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    @Transactional
    public PolicyDocument publish(
            String policyType, String version, UUID approverId, Instant effectiveAt, boolean materialChange) {
        PolicyType type = PolicyType.parse(policyType);
        Objects.requireNonNull(approverId, "approverId");
        Objects.requireNonNull(effectiveAt, "effectiveAt");
        PolicyDocument draft =
                policies.findByTypeAndVersion(type.name(), version).orElseThrow(ObjectForbiddenException::new);
        if (approverId.equals(draft.createdBy()) || !"DRAFT".equals(draft.lifecycle())) {
            throw new ObjectForbiddenException();
        }
        Instant publishedAt = clock.instant();
        if (effectiveAt.isBefore(publishedAt)
                || !policies.approve(draft.id(), approverId)
                || !policies.publish(draft.id(), publishedAt, effectiveAt)) {
            throw new StateConflictException();
        }
        PolicyDocument published = policies.findByTypeAndVersion(type.name(), version)
                .filter(document -> "PUBLISHED".equals(document.lifecycle()))
                .orElseThrow(StateConflictException::new);
        if (type.isMandatory() && materialChange) {
            supersession.markMaterialMandatoryChange(published);
        }
        return published;
    }
}
