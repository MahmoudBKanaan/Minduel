package com.minduel.consent.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PolicyDocumentRepository {
    PolicyDocument createDraft(PolicyDocument document);

    Optional<PolicyDocument> findByTypeAndVersion(String policyType, String version);

    List<PolicyDocument> findEffectivePublishedAt(Instant at);

    boolean approve(UUID documentId, UUID approverId);

    boolean publish(UUID documentId, Instant publishedAt, Instant effectiveAt);
}
