package com.minduel.consent.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.consent.domain.PolicyDocument;
import com.minduel.consent.domain.PolicyDocumentRepository;
import com.minduel.consent.domain.PolicyLocalisation;
import com.minduel.consent.domain.PolicyLocalisationRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

final class ListActivePoliciesUseCaseTest {
    private static final UUID CORRELATION_ID = UUID.fromString("018f6f5e-7b2c-7a41-8f6a-9d49f2d81c40");
    private static final Instant NOW = Instant.parse("2026-07-21T16:30:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final String HASH = "a".repeat(64);

    private InMemoryDocuments documents;
    private InMemoryLocalisations localisations;
    private ListActivePoliciesUseCase useCase;

    @BeforeEach
    void setUp() {
        documents = new InMemoryDocuments();
        localisations = new InMemoryLocalisations();
        useCase = new ListActivePoliciesUseCase(documents, localisations, CLOCK);
    }

    @Test
    void permitsUnauthenticatedPolicyDiscoveryBeforeConsent() {
        UUID creator = UUID.randomUUID();
        UUID approver = UUID.randomUUID();
        PolicyDocument terms = publish("TERMS", "1.0", creator, approver, NOW.minusSeconds(100));
        localisations.add(loc(terms.id(), "en", "Terms EN", "Terms body EN"));
        ActorContext actor = new ActorContext(CORRELATION_ID, Optional.empty(), "127.0.0.1");
        ListPoliciesResult result = useCase.list(new ListPoliciesQuery(ListPoliciesQuery.Language.en), actor);
        assertEquals(1, result.policies().size());
        assertEquals(ListPoliciesResult.Type.TERMS, result.policies().getFirst().type());
    }

    @Test
    void returnsActiveLocalisedPoliciesWithMandatoryStatus() {
        UUID creator = UUID.randomUUID();
        UUID approver = UUID.randomUUID();
        PolicyDocument terms = publish("TERMS", "1.0", creator, approver, NOW.minusSeconds(100));
        PolicyDocument privacy = publish("PRIVACY", "2.0", creator, approver, NOW.minusSeconds(90));
        PolicyDocument profiling = publish("PROFILING", "1.0", creator, approver, NOW.minusSeconds(85));
        PolicyDocument matching = publish("MATCHING_USE", "1.0", creator, approver, NOW.minusSeconds(82));
        PolicyDocument analytics = publish("OPTIONAL_ANALYTICS", "1.0", creator, approver, NOW.minusSeconds(80));
        // Superseded older terms — lower effective time; repository returns DESC so latest wins.
        publish("TERMS", "0.9", creator, approver, NOW.minusSeconds(200));

        localisations.add(loc(terms.id(), "en", "Terms EN", "Terms body EN"));
        localisations.add(loc(terms.id(), "ar", "Terms AR", "Terms body AR"));
        localisations.add(loc(privacy.id(), "en", "Privacy EN", "Privacy body EN"));
        localisations.add(loc(profiling.id(), "en", "Profiling EN", "Profiling body EN"));
        localisations.add(loc(matching.id(), "en", "Matching EN", "Matching body EN"));
        localisations.add(loc(analytics.id(), "en", "Analytics EN", "Analytics body EN"));
        // Arabic privacy missing — should not appear for ar request.

        ListPoliciesResult en =
                useCase.list(new ListPoliciesQuery(ListPoliciesQuery.Language.en), authenticatedActor());
        assertEquals(5, en.policies().size());
        assertTrue(en.policies().stream()
                .anyMatch(
                        p -> p.type() == ListPoliciesResult.Type.TERMS && p.mandatory() && "1.0".equals(p.version())));
        assertTrue(en.policies().stream().anyMatch(p -> p.type() == ListPoliciesResult.Type.PRIVACY && p.mandatory()));
        assertTrue(
                en.policies().stream().anyMatch(p -> p.type() == ListPoliciesResult.Type.PROFILING && p.mandatory()));
        assertTrue(en.policies().stream()
                .anyMatch(p -> p.type() == ListPoliciesResult.Type.MATCHING_USE && p.mandatory()));
        assertTrue(en.policies().stream()
                .anyMatch(p -> p.type() == ListPoliciesResult.Type.OPTIONAL_ANALYTICS && !p.mandatory()));
        // Mandatory first.
        assertTrue(en.policies().getFirst().mandatory());

        ListPoliciesResult ar =
                useCase.list(new ListPoliciesQuery(ListPoliciesQuery.Language.ar), authenticatedActor());
        assertEquals(1, ar.policies().size());
        assertEquals(ListPoliciesResult.Type.TERMS, ar.policies().getFirst().type());
        assertEquals("Terms AR", ar.policies().getFirst().title());
        assertTrue(ar.policies().getFirst().mandatory());
    }

    @Test
    void rejectsInvalidPublishedPolicyState() {
        ListActivePoliciesUseCase broken = new ListActivePoliciesUseCase(documents, localisations, CLOCK) {
            @Override
            public ListPoliciesResult listForActor(ListPoliciesQuery query, ActorContext actorContext) {
                return new ListPoliciesResult(List.of(new ListPoliciesResult.Policy(
                        ListPoliciesResult.Type.TERMS,
                        "1.0",
                        "Terms",
                        "Body",
                        true,
                        java.time.OffsetDateTime.parse("2026-07-18T10:00:00Z"),
                        "not-a-sha256")));
            }
        };
        assertThrows(
                StateConflictException.class,
                () -> broken.list(new ListPoliciesQuery(ListPoliciesQuery.Language.en), authenticatedActor()));
    }

    @Test
    void skipsDocumentsWithoutRequestedLanguage() {
        UUID creator = UUID.randomUUID();
        UUID approver = UUID.randomUUID();
        PolicyDocument community = publish("COMMUNITY_RULES", "1.0", creator, approver, NOW.minusSeconds(5));
        localisations.add(loc(community.id(), "ar", "Rules AR", "Body AR"));

        ListPoliciesResult en =
                useCase.list(new ListPoliciesQuery(ListPoliciesQuery.Language.en), authenticatedActor());
        assertTrue(en.policies().isEmpty());
        assertFalse(useCase.list(new ListPoliciesQuery(ListPoliciesQuery.Language.ar), authenticatedActor())
                .policies()
                .isEmpty());
    }

    private PolicyDocument publish(String type, String version, UUID creator, UUID approver, Instant effectiveAt) {
        PolicyDocument draft = new PolicyDocument(
                UUID.randomUUID(),
                type,
                version,
                "DRAFT",
                Optional.empty(),
                Optional.empty(),
                HASH,
                creator,
                Optional.empty());
        documents.createDraft(draft);
        documents.approve(draft.id(), approver);
        documents.publish(draft.id(), effectiveAt.minusSeconds(1), effectiveAt);
        return documents.findByTypeAndVersion(type, version).orElseThrow();
    }

    private static PolicyLocalisation loc(UUID documentId, String language, String title, String body) {
        return new PolicyLocalisation(UUID.randomUUID(), documentId, language, title, body, HASH);
    }

    private static ActorContext authenticatedActor() {
        return new ActorContext(CORRELATION_ID, Optional.of(UUID.randomUUID()), "127.0.0.1");
    }

    static final class InMemoryDocuments implements PolicyDocumentRepository {
        final Map<UUID, PolicyDocument> byId = new ConcurrentHashMap<>();

        @Override
        public PolicyDocument createDraft(PolicyDocument document) {
            byId.put(document.id(), document);
            return document;
        }

        @Override
        public Optional<PolicyDocument> findByTypeAndVersion(String policyType, String version) {
            return byId.values().stream()
                    .filter(d ->
                            d.policyType().equals(policyType) && d.version().equals(version))
                    .findFirst();
        }

        @Override
        public List<PolicyDocument> findEffectivePublishedAt(Instant at) {
            return byId.values().stream()
                    .filter(d -> "PUBLISHED".equals(d.lifecycle()))
                    .filter(d -> d.effectiveAt().map(e -> !e.isAfter(at)).orElse(false))
                    .sorted(Comparator.comparing(
                                    (PolicyDocument d) -> d.effectiveAt().orElse(Instant.EPOCH))
                            .reversed())
                    .toList();
        }

        @Override
        public boolean approve(UUID documentId, UUID approverId) {
            PolicyDocument d = byId.get(documentId);
            if (d == null) {
                return false;
            }
            byId.put(
                    documentId,
                    new PolicyDocument(
                            d.id(),
                            d.policyType(),
                            d.version(),
                            "APPROVED",
                            d.publishedAt(),
                            d.effectiveAt(),
                            d.contentHash(),
                            d.createdBy(),
                            Optional.of(approverId)));
            return true;
        }

        @Override
        public boolean publish(UUID documentId, Instant publishedAt, Instant effectiveAt) {
            PolicyDocument d = byId.get(documentId);
            if (d == null) {
                return false;
            }
            byId.put(
                    documentId,
                    new PolicyDocument(
                            d.id(),
                            d.policyType(),
                            d.version(),
                            "PUBLISHED",
                            Optional.of(publishedAt),
                            Optional.of(effectiveAt),
                            d.contentHash(),
                            d.createdBy(),
                            d.approvedBy()));
            return true;
        }
    }

    static final class InMemoryLocalisations implements PolicyLocalisationRepository {
        final List<PolicyLocalisation> rows = new ArrayList<>();

        @Override
        public PolicyLocalisation add(PolicyLocalisation localisation) {
            rows.add(localisation);
            return localisation;
        }

        @Override
        public Optional<PolicyLocalisation> findByDocumentAndLanguage(UUID policyDocumentId, String language) {
            return rows.stream()
                    .filter(l -> l.policyDocumentId().equals(policyDocumentId)
                            && l.language().equals(language))
                    .findFirst();
        }

        @Override
        public List<PolicyLocalisation> findByDocument(UUID policyDocumentId) {
            return rows.stream()
                    .filter(l -> l.policyDocumentId().equals(policyDocumentId))
                    .toList();
        }
    }
}
