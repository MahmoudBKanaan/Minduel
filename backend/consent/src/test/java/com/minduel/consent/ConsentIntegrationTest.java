package com.minduel.consent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.consent.application.ActorContext;
import com.minduel.consent.application.PolicySupersessionService;
import com.minduel.consent.application.RecordConsentCommand;
import com.minduel.consent.application.RecordConsentResult;
import com.minduel.consent.application.RecordConsentUseCase;
import com.minduel.consent.application.port.ConsentChangedEventPort;
import com.minduel.consent.application.port.ConsentChangedEventPort.ConsentChangedEvent;
import com.minduel.consent.application.port.ConsentIdempotencyPort;
import com.minduel.consent.domain.ConsentRecord;
import com.minduel.consent.domain.ConsentRecordRepository;
import com.minduel.consent.domain.PolicyDocument;
import com.minduel.consent.domain.PolicyDocumentRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Concurrent duplicate acceptance and withdrawal under shared idempotency keys. */
final class ConsentIntegrationTest {
    private static final Instant NOW = Instant.parse("2026-07-23T10:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final String HASH = "4".repeat(64);
    private static final UUID CORRELATION = UUID.fromString("018f6f5e-7b2c-7a41-8f6a-9d49f2d81c90");

    private ThreadSafeConsents consents;
    private ThreadSafeIdempotency idempotency;
    private RecordingEvents events;
    private RecordConsentUseCase useCase;
    private UUID accountId;
    private ActorContext actor;

    @BeforeEach
    void setUp() {
        InMemoryPolicies policies = new InMemoryPolicies();
        consents = new ThreadSafeConsents();
        idempotency = new ThreadSafeIdempotency();
        events = new RecordingEvents();
        PolicySupersessionService supersession = new PolicySupersessionService(policies, consents, CLOCK);
        useCase = new RecordConsentUseCase(policies, consents, events, idempotency, supersession, CLOCK);
        accountId = UUID.randomUUID();
        actor = new ActorContext(CORRELATION, Optional.of(accountId), "203.0.113.70");
        publish(policies, "OPTIONAL_ANALYTICS", "1.0");
    }

    @Test
    void concurrentDuplicateAcceptanceReplaysSingleRecord() throws Exception {
        String key = "concurrent-accept-key-01";
        int workers = 12;
        List<RecordConsentResult> results = runConcurrent(workers, () -> useCase.record(acceptCommand(key), actor));

        Set<UUID> ids = new HashSet<>();
        for (RecordConsentResult r : results) {
            assertEquals(RecordConsentCommand.Decision.ACCEPT, r.decision());
            ids.add(r.consentId());
        }
        assertEquals(1, ids.size(), "duplicate concurrent accepts must collapse to one consent id");
        assertEquals(1, consents.historySize(accountId, "OPTIONAL_ANALYTICS"));
        assertEquals(1, events.published.size());
    }

    @Test
    void concurrentDuplicateWithdrawalReplaysSingleRecord() throws Exception {
        // Seed an accept first so withdrawal is meaningful history.
        useCase.record(acceptCommand("seed-accept-key-aaaa"), actor);
        events.published.clear();

        String key = "concurrent-withdraw-key-01";
        int workers = 12;
        List<RecordConsentResult> results = runConcurrent(workers, () -> useCase.record(withdrawCommand(key), actor));

        Set<UUID> ids = new HashSet<>();
        for (RecordConsentResult r : results) {
            assertEquals(RecordConsentCommand.Decision.WITHDRAW, r.decision());
            ids.add(r.consentId());
        }
        assertEquals(1, ids.size(), "duplicate concurrent withdrawals must collapse to one consent id");
        // seed accept + one withdraw
        assertEquals(2, consents.historySize(accountId, "OPTIONAL_ANALYTICS"));
        assertEquals(1, events.published.size());
        assertTrue(consents.findLatest(accountId, "OPTIONAL_ANALYTICS")
                .orElseThrow()
                .consentDecision()
                .isWithdrawal());
    }

    @Test
    void concurrentAcceptAndWithdrawWithDistinctKeysBothAppend() throws Exception {
        String acceptKey = "race-accept-key-aaaaaa";
        String withdrawKey = "race-withdraw-key-bbbb";
        CountDownLatch gate = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        Future<RecordConsentResult> acceptFuture = pool.submit(() -> {
            gate.await(5, TimeUnit.SECONDS);
            return useCase.record(acceptCommand(acceptKey), actor);
        });
        Future<RecordConsentResult> withdrawFuture = pool.submit(() -> {
            gate.await(5, TimeUnit.SECONDS);
            return useCase.record(withdrawCommand(withdrawKey), actor);
        });
        gate.countDown();
        RecordConsentResult a = acceptFuture.get(10, TimeUnit.SECONDS);
        RecordConsentResult w = withdrawFuture.get(10, TimeUnit.SECONDS);
        pool.shutdown();
        assertTrue(pool.awaitTermination(5, TimeUnit.SECONDS));

        assertEquals(RecordConsentCommand.Decision.ACCEPT, a.decision());
        assertEquals(RecordConsentCommand.Decision.WITHDRAW, w.decision());
        assertEquals(2, consents.historySize(accountId, "OPTIONAL_ANALYTICS"));
        assertEquals(2, events.published.size());
    }

    private List<RecordConsentResult> runConcurrent(int workers, Callable<RecordConsentResult> task) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(workers);
        CountDownLatch gate = new CountDownLatch(1);
        List<Future<RecordConsentResult>> futures = new ArrayList<>();
        for (int i = 0; i < workers; i++) {
            futures.add(pool.submit(() -> {
                gate.await(5, TimeUnit.SECONDS);
                return task.call();
            }));
        }
        gate.countDown();
        List<RecordConsentResult> results = new ArrayList<>();
        for (Future<RecordConsentResult> f : futures) {
            results.add(f.get(15, TimeUnit.SECONDS));
        }
        pool.shutdown();
        assertTrue(pool.awaitTermination(5, TimeUnit.SECONDS));
        return results;
    }

    private static RecordConsentCommand acceptCommand(String key) {
        return new RecordConsentCommand(
                "OPTIONAL_ANALYTICS",
                "1.0",
                RecordConsentCommand.Decision.ACCEPT,
                RecordConsentCommand.Language.en,
                "settings/privacy",
                key);
    }

    private static RecordConsentCommand withdrawCommand(String key) {
        return new RecordConsentCommand(
                "OPTIONAL_ANALYTICS",
                "1.0",
                RecordConsentCommand.Decision.WITHDRAW,
                RecordConsentCommand.Language.en,
                "settings/privacy",
                key);
    }

    private static void publish(InMemoryPolicies policies, String type, String version) {
        UUID creator = UUID.randomUUID();
        UUID approver = UUID.randomUUID();
        PolicyDocument draft = PolicyDocument.draft(UUID.randomUUID(), type, version, HASH, creator);
        policies.createDraft(draft);
        PolicyDocument published = draft.submitForReview(approver).activate(NOW.minusSeconds(60), NOW.minusSeconds(30));
        policies.byId.put(published.id(), published);
    }

    static final class ThreadSafeConsents implements ConsentRecordRepository {
        private final List<ConsentRecord> rows = Collections.synchronizedList(new ArrayList<>());

        @Override
        public ConsentRecord record(ConsentRecord consent) {
            rows.add(consent);
            return consent;
        }

        @Override
        public Optional<ConsentRecord> findLatest(UUID accountId, String consentType) {
            synchronized (rows) {
                return rows.stream()
                        .filter(r -> r.accountId().equals(accountId)
                                && r.consentType().equals(consentType))
                        .reduce((a, b) -> b);
            }
        }

        @Override
        public List<ConsentRecord> findHistory(UUID accountId, String consentType) {
            synchronized (rows) {
                return rows.stream()
                        .filter(r -> r.accountId().equals(accountId)
                                && r.consentType().equals(consentType))
                        .toList();
            }
        }

        int historySize(UUID accountId, String consentType) {
            return findHistory(accountId, consentType).size();
        }
    }

    static final class ThreadSafeIdempotency implements ConsentIdempotencyPort {
        private final ConcurrentHashMap<String, RecordConsentResult> store = new ConcurrentHashMap<>();

        @Override
        public Optional<RecordConsentResult> find(UUID accountId, String operation, String idempotencyKey) {
            return Optional.ofNullable(store.get(accountId + ":" + operation + ":" + idempotencyKey));
        }

        @Override
        public void store(UUID accountId, String operation, String idempotencyKey, RecordConsentResult result) {
            store.put(accountId + ":" + operation + ":" + idempotencyKey, result);
        }
    }

    static final class RecordingEvents implements ConsentChangedEventPort {
        final List<ConsentChangedEvent> published = Collections.synchronizedList(new ArrayList<>());

        @Override
        public void publish(ConsentChangedEvent event) {
            published.add(event);
        }
    }

    static final class InMemoryPolicies implements PolicyDocumentRepository {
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
}
