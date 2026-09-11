package com.minduel.privacy.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minduel.privacy.domain.ProcessorOperation;
import com.minduel.privacy.domain.ProcessorOperationRepository;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Arrays;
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
@ContextConfiguration(classes = ProcessorOperationRepositoryTest.PersistenceTestConfiguration.class)
@Import(ProcessorOperationRepositoryAdapter.class)
@Testcontainers
class ProcessorOperationRepositoryTest {
    private static final DockerImageName POSTGRES_18 = DockerImageName.parse(
                    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938")
            .asCompatibleSubstituteFor("postgres");

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer(POSTGRES_18)
            .withDatabaseName("minduel_processor_operation_repository")
            .withUsername("postgres")
            .withPassword("test-only");

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        PrivacyRepositoryMigrations.migrate(postgres);
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("spring.flyway.locations", ProcessorOperationRepositoryTest::migrationLocations);
        registry.add("spring.flyway.enabled", () -> "false");
    }

    @Autowired
    private ProcessorOperationRepositoryAdapter operations;

    @Autowired
    private DataSource dataSource;

    @Test
    void recordsAndQueriesDomainOperationsWithoutPayloadColumns() {
        UUID requestId = insertPrivacyRequest();
        ProcessorOperation operation = operation(UUID.randomUUID(), requestId, "livekit", "DELETE");
        operations.record(operation);
        assertThat(operations.findById(operation.id())).contains(operation);
        assertThat(operations.findByRequestProcessorOperation(requestId, "livekit", "DELETE"))
                .contains(operation);
        assertThat(operations.findByPrivacyRequest(requestId)).containsExactly(operation);
        assertThat(operations.findByStatus("REQUESTED")).contains(operation);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void foreignKeysOperationStatusAndTerminalConstraintsAreEnforced() {
        UUID requestId = insertPrivacyRequest();
        assertInvalid(UUID.randomUUID(), "livekit", "DELETE", "REQUESTED", REQUESTED, null, null);
        assertInvalid(requestId, " ", "DELETE", "REQUESTED", REQUESTED, null, null);
        assertInvalid(requestId, "livekit", "UNKNOWN", "REQUESTED", REQUESTED, null, null);
        assertInvalid(requestId, "livekit", "DELETE", "UNKNOWN", REQUESTED, null, null);
        assertInvalid(requestId, "livekit", "DELETE", "COMPLETED", REQUESTED, null, null);
        assertInvalid(requestId, "livekit", "DELETE", "REQUESTED", REQUESTED, REQUESTED.plusSeconds(1), null);
        assertInvalid(requestId, "livekit", "DELETE", "COMPLETED", REQUESTED, REQUESTED.minusSeconds(1), "ev-1");
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void uniqueRequestProcessorOperationAndConcurrentIdentityAreForbidden() throws Exception {
        UUID requestId = insertPrivacyRequest();
        operations.record(operation(UUID.randomUUID(), requestId, "livekit", "DELETE"));
        assertThatThrownBy(() -> operations.record(operation(UUID.randomUUID(), requestId, "livekit", "DELETE")))
                .isInstanceOf(DataIntegrityViolationException.class);

        UUID concurrentId = UUID.randomUUID();
        UUID concurrentRequest = insertPrivacyRequest();
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(
                    () -> recordAfter(start, operation(concurrentId, concurrentRequest, "fcm", "EXPORT")));
            var second = executor.submit(
                    () -> recordAfter(start, operation(concurrentId, concurrentRequest, "fcm", "EXPORT")));
            start.countDown();
            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void optimisticTransitionAllowsOneWriterAndRejectsStaleStatus() throws Exception {
        ProcessorOperation concurrent =
                operations.record(operation(UUID.randomUUID(), insertPrivacyRequest(), "livekit", "DELETE"));
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var processing = executor.submit(() -> transitionAfter(start, concurrent.id(), "PROCESSING", null, null));
            var failed = executor.submit(() -> transitionAfter(start, concurrent.id(), "FAILED", COMPLETED, "ev-fail"));
            start.countDown();
            assertThat(Arrays.asList(processing.get(), failed.get())).containsExactlyInAnyOrder(true, false);
        }
        assertThat(operations.transition(concurrent.id(), "REQUESTED", "PROCESSING", null, null))
                .isFalse();

        ProcessorOperation sequential =
                operations.record(operation(UUID.randomUUID(), insertPrivacyRequest(), "fcm", "EXPORT"));
        assertThat(operations.transition(sequential.id(), "REQUESTED", "PROCESSING", null, null))
                .isTrue();
        assertThat(operations.transition(sequential.id(), "PROCESSING", "COMPLETED", COMPLETED, "ev-ok"))
                .isTrue();
        assertThat(operations.transition(sequential.id(), "PROCESSING", "FAILED", COMPLETED, "ev-late"))
                .isFalse();
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void primaryQueriesHaveSupportingIndexes() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("SET enable_seqscan = off");
        assertThat(explain(
                        jdbc,
                        "WHERE privacy_request_id='00000000-0000-0000-0000-000000000001' " + "AND status='REQUESTED'"))
                .containsAnyOf("idx_processor_operation_request_status", "idx_processor_operation_status_requested");
        assertThat(explain(jdbc, "WHERE status='REQUESTED' ORDER BY requested_at"))
                .contains("idx_processor_operation_status_requested");
        assertThat(explain(
                        jdbc,
                        "WHERE privacy_request_id='00000000-0000-0000-0000-000000000001' "
                                + "AND processor_key='livekit' AND operation='DELETE'"))
                .containsAnyOf(
                        "uq_processor_operation_request_processor_operation", "idx_processor_operation_request_status");
    }

    @Test
    void repositoryBoundaryExposesOnlyDomainOperations() {
        assertThat(ProcessorOperationRepository.class.getDeclaredMethods())
                .extracting(Method::getName)
                .containsExactlyInAnyOrder(
                        "record",
                        "findById",
                        "findByRequestProcessorOperation",
                        "findByPrivacyRequest",
                        "findByStatus",
                        "transition");
        assertThat(ProcessorOperationRepository.class.getDeclaredMethods())
                .allSatisfy(method -> assertThat(method.getReturnType()).isNotEqualTo(ProcessorOperationEntity.class));
    }

    private boolean recordAfter(CountDownLatch start, ProcessorOperation operation) throws InterruptedException {
        start.await();
        try {
            operations.record(operation);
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
            CountDownLatch start, UUID id, String nextStatus, Instant completedAt, String evidenceRef)
            throws InterruptedException {
        start.await();
        return operations.transition(id, "REQUESTED", nextStatus, completedAt, evidenceRef);
    }

    private void assertInvalid(
            UUID privacyRequestId,
            String processorKey,
            String operation,
            String status,
            Instant requestedAt,
            Instant completedAt,
            String evidenceRef) {
        assertThatThrownBy(() -> new JdbcTemplate(dataSource)
                        .update(
                                """
                        INSERT INTO minduel.processor_operation
                            (id,privacy_request_id,processor_key,operation,status,
                             requested_at,completed_at,evidence_ref)
                        VALUES (?,?,?,?,?,?,?,?)
                        """,
                                UUID.randomUUID(),
                                privacyRequestId,
                                processorKey,
                                operation,
                                status,
                                PrivacyRepositoryMigrations.timestamp(requestedAt),
                                PrivacyRepositoryMigrations.timestamp(completedAt),
                                evidenceRef))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private UUID insertPrivacyRequest() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        UUID accountId = UUID.randomUUID();
        UUID requestId = UUID.randomUUID();
        jdbc.update("INSERT INTO minduel.account (id, status) VALUES (?, 'ACTIVE')", accountId);
        jdbc.update(
                """
                INSERT INTO minduel.privacy_request
                    (id,account_id,type,status,requested_at,due_at,completed_at,
                     export_object_key,expires_at,retained_scope,version)
                VALUES (? ,?,'DELETION','PROCESSING',?,?,NULL,NULL,NULL,CAST('[]' AS jsonb),0)
                """,
                requestId,
                accountId,
                PrivacyRepositoryMigrations.timestamp(REQUESTED),
                PrivacyRepositoryMigrations.timestamp(DUE));
        return requestId;
    }

    private static ProcessorOperation operation(UUID id, UUID requestId, String processorKey, String operation) {
        return new ProcessorOperation(id, requestId, processorKey, operation, "REQUESTED", REQUESTED, null, null);
    }

    private static String explain(JdbcTemplate jdbc, String predicate) {
        return String.join(
                "\n",
                jdbc.queryForList("EXPLAIN SELECT * FROM minduel.processor_operation " + predicate, String.class));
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
    private static final Instant COMPLETED = REQUESTED.plusSeconds(30);

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @EntityScan(basePackageClasses = ProcessorOperationEntity.class)
    @EnableJpaRepositories(basePackageClasses = SpringDataProcessorOperationRepository.class)
    static class PersistenceTestConfiguration {}
}
