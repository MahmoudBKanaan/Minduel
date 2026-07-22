package com.minduel.consent.application;

import com.minduel.consent.domain.PolicyDocument;
import com.minduel.consent.domain.PolicyDocumentRepository;
import com.minduel.consent.domain.PolicyLocalisation;
import com.minduel.consent.domain.PolicyLocalisationRepository;
import com.minduel.consent.domain.PolicyType;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Returns active published policies localised for the requested language, including mandatory
 * status (KB consent / policy publication). Read-only; no idempotency key.
 */
@Service
public class ListActivePoliciesUseCase {
    private static final int MAX_POLICIES = 20;

    private final PolicyDocumentRepository documents;
    private final PolicyLocalisationRepository localisations;
    private final Clock clock;

    public ListActivePoliciesUseCase(
            PolicyDocumentRepository documents, PolicyLocalisationRepository localisations, Clock clock) {
        this.documents = Objects.requireNonNull(documents, "documents");
        this.localisations = Objects.requireNonNull(localisations, "localisations");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public ListPoliciesResult list(ListPoliciesQuery query, ActorContext actorContext) {
        if (query == null || actorContext == null || actorContext.correlationId() == null) {
            throw new IllegalArgumentException("Policy query and actor context are required");
        }
        if (actorContext.accountId().isEmpty()) {
            throw new AuthenticationFailureException();
        }
        ListPoliciesResult result = listForActor(query, actorContext);
        return validatePublishedShape(result);
    }

    @Transactional(readOnly = true)
    public ListPoliciesResult listForActor(ListPoliciesQuery query, ActorContext actorContext) {
        Objects.requireNonNull(query, "query");
        Objects.requireNonNull(actorContext, "actorContext");
        Instant now = clock.instant();
        String language = query.language().name();

        List<PolicyDocument> published = documents.findEffectivePublishedAt(now);
        Map<PolicyType, PolicyDocument> latestByType = new LinkedHashMap<>();
        for (PolicyDocument document : published) {
            Optional<PolicyType> type = PolicyType.tryParse(document.policyType());
            if (type.isEmpty()) {
                continue;
            }
            // Repository orders by effective_at DESC — first seen is the active version for the type.
            latestByType.putIfAbsent(type.get(), document);
        }

        List<ListPoliciesResult.Policy> policies = new ArrayList<>();
        for (Map.Entry<PolicyType, PolicyDocument> entry : latestByType.entrySet()) {
            PolicyType type = entry.getKey();
            PolicyDocument document = entry.getValue();
            if (document.publishedAt().isEmpty() || document.effectiveAt().isEmpty()) {
                continue;
            }
            Optional<PolicyLocalisation> localisation =
                    localisations.findByDocumentAndLanguage(document.id(), language);
            if (localisation.isEmpty()) {
                continue;
            }
            PolicyLocalisation text = localisation.get();
            policies.add(new ListPoliciesResult.Policy(
                    toResultType(type),
                    document.version(),
                    text.title(),
                    text.body(),
                    type.isMandatory(),
                    toOffset(document.publishedAt().orElseThrow()),
                    text.bodyHash()));
        }

        policies.sort(Comparator.comparing(ListPoliciesResult.Policy::mandatory)
                .reversed()
                .thenComparing(p -> p.type().name())
                .thenComparing(ListPoliciesResult.Policy::version));

        return new ListPoliciesResult(policies);
    }

    private static ListPoliciesResult validatePublishedShape(ListPoliciesResult result) {
        if (result == null || result.policies().size() > MAX_POLICIES) {
            throw new StateConflictException();
        }
        for (ListPoliciesResult.Policy policy : result.policies()) {
            if (policy == null
                    || policy.type() == null
                    || policy.version() == null
                    || policy.version().isBlank()
                    || policy.title() == null
                    || policy.title().isBlank()
                    || policy.body() == null
                    || policy.body().isBlank()
                    || policy.publishedAt() == null
                    || policy.hash() == null
                    || !policy.hash().matches("^[a-f0-9]{64}$")) {
                throw new StateConflictException();
            }
        }
        return result;
    }

    private static ListPoliciesResult.Type toResultType(PolicyType type) {
        return switch (type) {
            case TERMS -> ListPoliciesResult.Type.TERMS;
            case PRIVACY -> ListPoliciesResult.Type.PRIVACY;
            case COMMUNITY_RULES -> ListPoliciesResult.Type.COMMUNITY_RULES;
            case PROFILING -> ListPoliciesResult.Type.PROFILING;
            case MATCHING_USE -> ListPoliciesResult.Type.MATCHING_USE;
            case OPTIONAL_ANALYTICS -> ListPoliciesResult.Type.OPTIONAL_ANALYTICS;
            case MARKETING -> ListPoliciesResult.Type.MARKETING;
        };
    }

    private static OffsetDateTime toOffset(Instant instant) {
        return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }
}
