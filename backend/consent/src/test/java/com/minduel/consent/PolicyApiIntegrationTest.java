package com.minduel.consent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.consent.application.ActorContext;
import com.minduel.consent.application.ListActivePoliciesUseCase;
import com.minduel.consent.application.ListPoliciesQuery;
import com.minduel.consent.application.ListPoliciesResult;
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

/**
 * Policy list integration: English/Arabic retrieval and active (latest published) version selection.
 */
final class PolicyApiIntegrationTest {
    private static final UUID CORRELATION_ID = UUID.fromString("018f6f5e-7b2c-7a41-8f6a-9d49f2d81c80");
    private static final Instant NOW = Instant.parse("2026-07-22T20:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final String HASH_V1 = "2".repeat(64);
    private static final String HASH_V2 = "3".repeat(64);

    private InMemoryDocuments documents;
    private InMemoryLocalisations localisations;
    private ListActivePoliciesUseCase useCase;
    private UUID accountId;

    @BeforeEach
    void setUp() {
        documents = new InMemoryDocuments();
        localisations = new InMemoryLocalisations();
        useCase = new ListActivePoliciesUseCase(documents, localisations, CLOCK);
        accountId = UUID.randomUUID();

        PolicyDocument termsV1 = publish("TERMS", "1.0", HASH_V1, NOW.minusSeconds(500));
        PolicyDocument termsV2 = publish("TERMS", "2.0", HASH_V2, NOW.minusSeconds(100));
        PolicyDocument privacy = publish("PRIVACY", "1.0", HASH_V1, NOW.minusSeconds(200));

        // Supersede v1 in store by leaving both published but v2 newer effective — use case picks latest.
        localisations.add(loc(termsV1.id(), "en", "Terms v1 EN", "Body terms v1 EN", HASH_V1));
        localisations.add(loc(termsV1.id(), "ar", "Terms v1 AR", "Body terms v1 AR", HASH_V1));
        localisations.add(loc(termsV2.id(), "en", "Terms v2 EN", "Body terms v2 EN", HASH_V2));
        localisations.add(loc(termsV2.id(), "ar", "Terms v2 AR", "Body terms v2 AR", HASH_V2));
        localisations.add(loc(privacy.id(), "en", "Privacy EN", "Body privacy EN", HASH_V1));
        localisations.add(loc(privacy.id(), "ar", "Privacy AR", "Body privacy AR", HASH_V1));
    }

    @Test
    void retrievesEnglishLocalisationAndActiveVersion() {
        ListPoliciesResult en =
                useCase.list(new ListPoliciesQuery(ListPoliciesQuery.Language.en), authenticatedActor());

        ListPoliciesResult.Policy terms = en.policies().stream()
                .filter(p -> p.type() == ListPoliciesResult.Type.TERMS)
                .findFirst()
                .orElseThrow();
        assertEquals("2.0", terms.version());
        assertEquals("Terms v2 EN", terms.title());
        assertEquals("Body terms v2 EN", terms.body());
        assertTrue(terms.mandatory());
        assertEquals(HASH_V2, terms.hash());

        assertTrue(en.policies().stream()
                .anyMatch(p -> p.type() == ListPoliciesResult.Type.PRIVACY && "Privacy EN".equals(p.title())));
    }

    @Test
    void retrievesArabicLocalisationAndActiveVersion() {
        ListPoliciesResult ar =
                useCase.list(new ListPoliciesQuery(ListPoliciesQuery.Language.ar), authenticatedActor());

        ListPoliciesResult.Policy terms = ar.policies().stream()
                .filter(p -> p.type() == ListPoliciesResult.Type.TERMS)
                .findFirst()
                .orElseThrow();
        assertEquals("2.0", terms.version());
        assertEquals("Terms v2 AR", terms.title());
        assertEquals("Body terms v2 AR", terms.body());

        ListPoliciesResult.Policy privacy = ar.policies().stream()
                .filter(p -> p.type() == ListPoliciesResult.Type.PRIVACY)
                .findFirst()
                .orElseThrow();
        assertEquals("Privacy AR", privacy.title());
    }

    @Test
    void doesNotReturnOlderVersionWhenNewerActiveExists() {
        ListPoliciesResult en =
                useCase.list(new ListPoliciesQuery(ListPoliciesQuery.Language.en), authenticatedActor());
        long termsCount = en.policies().stream()
                .filter(p -> p.type() == ListPoliciesResult.Type.TERMS)
                .count();
        assertEquals(1, termsCount);
        assertTrue(en.policies().stream()
                .noneMatch(p -> p.type() == ListPoliciesResult.Type.TERMS && "1.0".equals(p.version())));
    }

    private PolicyDocument publish(String type, String version, String hash, Instant effectiveAt) {
        UUID creator = UUID.randomUUID();
        UUID approver = UUID.randomUUID();
        PolicyDocument draft = PolicyDocument.draft(UUID.randomUUID(), type, version, hash, creator);
        documents.createDraft(draft);
        PolicyDocument published = draft.submitForReview(approver).activate(effectiveAt.minusSeconds(1), effectiveAt);
        documents.byId.put(published.id(), published);
        return published;
    }

    private static PolicyLocalisation loc(UUID documentId, String language, String title, String body, String hash) {
        return new PolicyLocalisation(UUID.randomUUID(), documentId, language, title, body, hash);
    }

    private ActorContext authenticatedActor() {
        return new ActorContext(CORRELATION_ID, Optional.of(accountId), "203.0.113.55");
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
            return true;
        }

        @Override
        public boolean publish(UUID documentId, Instant publishedAt, Instant effectiveAt) {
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
