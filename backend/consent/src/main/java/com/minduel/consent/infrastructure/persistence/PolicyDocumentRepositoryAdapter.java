package com.minduel.consent.infrastructure.persistence;

import com.minduel.consent.domain.PolicyDocument;
import com.minduel.consent.domain.PolicyDocumentRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class PolicyDocumentRepositoryAdapter implements PolicyDocumentRepository {
    private final SpringDataPolicyDocumentRepository policies;

    PolicyDocumentRepositoryAdapter(SpringDataPolicyDocumentRepository policies) {
        this.policies = policies;
    }

    @Override
    @Transactional
    public PolicyDocument createDraft(PolicyDocument document) {
        if (!"DRAFT".equals(document.lifecycle()) || document.approvedBy().isPresent()) {
            throw new IllegalArgumentException("new policy documents must be unapproved drafts");
        }
        PolicyDocumentEntity entity = new PolicyDocumentEntity(
                document.id(),
                document.policyType(),
                document.version(),
                document.lifecycle(),
                document.publishedAt().orElse(null),
                document.effectiveAt().orElse(null),
                document.contentHash(),
                document.createdBy(),
                null);
        return toDomain(policies.saveAndFlush(entity));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<PolicyDocument> findByTypeAndVersion(String policyType, String version) {
        return policies.findByPolicyTypeAndVersion(policyType, version)
                .map(PolicyDocumentRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<PolicyDocument> findEffectivePublishedAt(Instant at) {
        return policies.findByLifecycleAndEffectiveAtLessThanEqualOrderByEffectiveAtDesc("PUBLISHED", at).stream()
                .map(PolicyDocumentRepositoryAdapter::toDomain)
                .toList();
    }

    @Override
    @Transactional
    public boolean approve(UUID documentId, UUID approverId) {
        return policies.approveDraft(documentId, approverId) == 1;
    }

    @Override
    @Transactional
    public boolean publish(UUID documentId, Instant publishedAt, Instant effectiveAt) {
        return policies.publishApproved(documentId, publishedAt, effectiveAt) == 1;
    }

    private static PolicyDocument toDomain(PolicyDocumentEntity entity) {
        return new PolicyDocument(
                entity.getId(),
                entity.getPolicyType(),
                entity.getVersion(),
                entity.getLifecycle(),
                Optional.ofNullable(entity.getPublishedAt()),
                Optional.ofNullable(entity.getEffectiveAt()),
                entity.getContentHash(),
                entity.getCreatedBy(),
                Optional.ofNullable(entity.getApprovedBy()));
    }
}
