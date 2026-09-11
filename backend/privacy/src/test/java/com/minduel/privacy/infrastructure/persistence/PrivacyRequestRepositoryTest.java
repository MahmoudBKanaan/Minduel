package com.minduel.privacy.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minduel.privacy.domain.PrivacyRequest;
import com.minduel.privacy.domain.PrivacyRequestRepository;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=validate")
@ContextConfiguration(classes = PrivacyRequestRepositoryTest.PersistenceTestConfiguration.class)
@Import(PrivacyRequestRepositoryAdapter.class)
@Testcontainers
class PrivacyRequestRepositoryTest {
    private static final DockerImageName POSTGRES_18 = DockerImageName.parse(
                    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938")
            .asCompatibleSubstituteFor("postgres");

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer(POSTGRES_18)
            .withDatabaseName("minduel_privacy_request_repository")
            .withUsername("postgres")
            .withPassword("test-only");

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        PrivacyRepositoryMigrations.migrate(postgres);
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("spring.flyway.locations", PrivacyRequestRepositoryTest::migrationLocations);
        registry.add("spring.flyway.enabled", () -> "false");
    }

    @Autowired
    private PrivacyRequestRepositoryAdapter requests;

    @Autowired
    private DataSource dataSource;

    @Test
    void submitsAndQueriesDomainRequestsAndWritesTransitionAudit() {
        UUID accountId = insertAccount();
        PrivacyRequest request = deletion(accountId, UUID.randomUUID(), "REQUESTED", null, 0);
        requests.submit(request);
        assertThat(requests.findById(request.id())).isPresent();
        assertThat(requests.findAccountRequests(accountId))
                .extracting(PrivacyRequest::id)
                .contains(request.id());
        assertThat(requests.findActiveDeletion(accountId))
                .map(PrivacyRequest::id)
                .contains(request.id());
        assertThat(requests.findDueQueue("DELETION", "REQUESTED", DUE, 25))
                .extracting(PrivacyRequest::id)
                .contains(request.id());
        Integer auditCount = new JdbcTemplate(dataSource)
                .queryForObject(
                        "SELECT COUNT(*) FROM minduel.privacy_request_transition_audit WHERE privacy_request_id=?",
                        Integer.class,
                        request.id());
        assertThat(auditCount).isEqualTo(1);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void foreignKeysTypeStatusAndTimeConstraintsAreEnforced() {
        UUID accountId = insertAccount();
        assertInvalid(UUID.randomUUID(), "DELETION", "REQUESTED", REQUESTED, DUE, null, null, null, "[]", 0);
        assertInvalid(accountId, "UNKNOWN", "REQUESTED", REQUESTED, DUE, null, null, null, "[]", 0);
        assertInvalid(accountId, "DELETION", "READY", REQUESTED, DUE, null, null, null, "[]", 0);
        assertInvalid(
                accountId, "DELETION", "REQUESTED", REQUESTED, REQUESTED.minusSeconds(1), null, null, null, "[]", 0);
        assertInvalid(accountId, "DELETION", "COMPLETED", REQUESTED, DUE, null, null, null, "[]", 0);
        assertInvalid(accountId, "DELETION", "REQUESTED", REQUESTED, DUE, null, null, null, "{}", 0);
        assertInvalid(accountId, "DELETION", "REQUESTED", REQUESTED, DUE, null, null, null, "[]", -1);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void oneActiveDeletionAndConcurrentIdentityAreForbidden() throws Exception {
        UUID accountId = insertAccount();
        requests.submit(deletion(accountId, UUID.randomUUID(), "REQUESTED", null, 0));
        assertThatThrownBy(() -> requests.submit(deletion(accountId, UUID.randomUUID(), "REQUESTED", null, 0)))
                .isInstanceOf(DataIntegrityViolationException.class);

        UUID concurrentId = UUID.randomUUID();
        UUID concurrentAccount = insertAccount();
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(
                    () -> submitAfter(start, deletion(concurrentAccount, concurrentId, "REQUESTED", null, 0)));
            var second = executor.submit(
                    () -> submitAfter(start, deletion(concurrentAccount, concurrentId, "REQUESTED", null, 0)));
            start.countDown();
            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void optimisticTransitionAllowsOneWriterAndRejectsStaleVersion() throws Exception {
        UUID accountId = insertAccount();
        PrivacyRequest request = requests.submit(deletion(accountId, UUID.randomUUID(), "REQUESTED", null, 0));
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var restricted =
                    executor.submit(() -> transitionAfter(start, request.id(), 0, "REQUESTED", "RESTRICTED", null));
            var processing =
                    executor.submit(() -> transitionAfter(start, request.id(), 0, "REQUESTED", "PROCESSING", null));
            start.countDown();
            assertThat(Arrays.asList(restricted.get(), processing.get())).containsExactlyInAnyOrder(true, false);
        }
        assertThat(requests.transition(request.id(), 0, "REQUESTED", "PROCESSING", null, null, null, List.of()))
                .isEmpty();
        PrivacyRequest current = requests.findById(request.id()).orElseThrow();
        assertThat(current.version()).isEqualTo(1);
        assertThat(requests.transition(
                        request.id(), 1, current.status(), "COMPLETED", COMPLETED, null, null, List.of("legal_hold")))
                .map(PrivacyRequest::version)
                .contains(2L);
        Integer auditCount = new JdbcTemplate(dataSource)
                .queryForObject(
                        "SELECT COUNT(*) FROM minduel.privacy_request_transition_audit WHERE privacy_request_id=?",
                        Integer.class,
                        request.id());
        assertThat(auditCount).isGreaterThanOrEqualTo(3);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void failuresBackOffAndDeadLetterAfterFiveAttempts() {
        UUID accountId = insertAccount();
        PrivacyRequest request = requests.submit(deletion(accountId, UUID.randomUUID(), "REQUESTED", null, 0));
        for (int attempt = 1; attempt <= 4; attempt++) {
            var failure = requests
                    .recordJobFailure(
                            request.id(), request.version(), "REQUESTED", DUE.plusSeconds(attempt * 100L), "simulated")
                    .orElseThrow();
            assertThat(failure.attempts()).isEqualTo(attempt);
            assertThat(failure.deadLettered()).isFalse();
            request = requests.findById(request.id()).orElseThrow();
        }
        var deadLetter = requests
                .recordJobFailure(request.id(), request.version(), "REQUESTED", DUE.plusSeconds(500), "simulated")
                .orElseThrow();
        assertThat(deadLetter.attempts()).isEqualTo(5);
        assertThat(deadLetter.deadLettered()).isTrue();
        assertThat(requests.findById(request.id())).map(PrivacyRequest::status).contains("FAILED");
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void primaryQueriesHaveSupportingIndexes() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("SET enable_seqscan = off");
        assertThat(explain(
                        jdbc,
                        "WHERE account_id='00000000-0000-0000-0000-000000000001' "
                                + "AND type='DELETION' AND status='REQUESTED'"))
                .containsAnyOf(
                        "uq_privacy_request_one_active_deletion",
                        "idx_privacy_request_account_type_requested",
                        "idx_privacy_request_due_job");
        assertThat(explain(
                        jdbc,
                        "WHERE account_id='00000000-0000-0000-0000-000000000001' "
                                + "AND type='EXPORT' ORDER BY requested_at DESC"))
                .contains("idx_privacy_request_account_type_requested");
        assertThat(explain(jdbc, "WHERE status='REQUESTED' AND due_at <= CURRENT_TIMESTAMP ORDER BY due_at"))
                .contains("idx_privacy_request_status_due");
    }

    @Test
    void repositoryBoundaryExposesOnlyDomainOperations() {
        assertThat(PrivacyRequestRepository.class.getDeclaredMethods())
                .extracting(Method::getName)
                .containsExactlyInAnyOrder(
                        "submit",
                        "findById",
                        "findAccountRequests",
                        "findActiveDeletion",
                        "findDueQueue",
                        "transition",
                        "recordJobFailure");
        assertThat(PrivacyRequestRepository.class.getDeclaredMethods())
                .allSatisfy(method -> assertThat(method.getReturnType()).isNotEqualTo(PrivacyRequestEntity.class));
    }

    private boolean submitAfter(CountDownLatch start, PrivacyRequest request) throws InterruptedException {
        start.await();
        try {
            requests.submit(request);
            return true;
        } catch (RuntimeException exception) {
            for (Throwable current = exception; current != null; current = current.getCause()) {
                if (current instanceof DataIntegrityViolationException
                        || current instanceof jakarta.persistence.EntityExistsException) {
                    return false;
                }
            }
            throw exception;
        }
    }

    private boolean transitionAfter(
            CountDownLatch start,
            UUID id,
            long expectedVersion,
            String expectedStatus,
            String nextStatus,
            Instant completedAt)
            throws InterruptedException {
        start.await();
        return requests
                .transition(id, expectedVersion, expectedStatus, nextStatus, completedAt, null, null, List.of())
                .isPresent();
    }

    private void assertInvalid(
            UUID accountId,
            String type,
            String status,
            Instant requestedAt,
            Instant dueAt,
            Instant completedAt,
            String exportObjectKey,
            Instant expiresAt,
            String retainedScope,
            long version) {
        assertThatThrownBy(() -> new JdbcTemplate(dataSource)
                        .update(
                                """
                        INSERT INTO minduel.privacy_request
                            (id,account_id,type,status,requested_at,due_at,completed_at,
                             export_object_key,expires_at,retained_scope,version)
                        VALUES (?,?,?,?,?,?,?,?,?,CAST(? AS jsonb),?)
                        """,
                                UUID.randomUUID(),
                                accountId,
                                type,
                                status,
                                PrivacyRepositoryMigrations.timestamp(requestedAt),
                                PrivacyRepositoryMigrations.timestamp(dueAt),
                                PrivacyRepositoryMigrations.timestamp(completedAt),
                                exportObjectKey,
                                PrivacyRepositoryMigrations.timestamp(expiresAt),
                                retainedScope,
                                version))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private UUID insertAccount() {
        UUID accountId = UUID.randomUUID();
        new JdbcTemplate(dataSource).update("INSERT INTO minduel.account (id, status) VALUES (?, 'ACTIVE')", accountId);
        return accountId;
    }

    private static PrivacyRequest deletion(UUID accountId, UUID id, String status, Instant completedAt, long version) {
        return new PrivacyRequest(
                id, accountId, "DELETION", status, REQUESTED, DUE, completedAt, null, null, List.of(), version);
    }

    private static String explain(JdbcTemplate jdbc, String predicate) {
        return String.join(
                "\n", jdbc.queryForList("EXPLAIN SELECT * FROM minduel.privacy_request " + predicate, String.class));
    }

    private static String migrationLocations() {
        Path current = Path.of("").toAbsolutePath();
        while (current != null) {
            Path application = current.resolve("backend/application/src/main/resources/db/migration");
            Path identity = current.resolve("backend/identity/src/main/resources/db/migration");
            if (Files.isDirectory(application) && Files.isDirectory(identity)) {
                return "filesystem:" + application.toAbsolutePath().toString().replace('\\', '/')
                        + ",filesystem:" + identity.toAbsolutePath().toString().replace('\\', '/')
                        + ",classpath:db/migration";
            }
            current = current.getParent();
        }
        throw new IllegalStateException("Cannot locate prerequisite database migrations");
    }

    private static final Instant REQUESTED = Instant.parse("2026-07-18T12:00:00Z");
    private static final Instant DUE = REQUESTED.plusSeconds(86400);
    private static final Instant COMPLETED = REQUESTED.plusSeconds(3600);

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @EntityScan(basePackageClasses = PrivacyRequestEntity.class)
    @EnableJpaRepositories(basePackageClasses = SpringDataPrivacyRequestRepository.class)
    static class PersistenceTestConfiguration {}
}
