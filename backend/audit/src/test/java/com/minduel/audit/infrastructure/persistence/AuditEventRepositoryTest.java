package com.minduel.audit.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minduel.audit.domain.AuditEvent;
import com.minduel.audit.domain.AuditEventRepository;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Arrays;
import java.util.Map;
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
@ContextConfiguration(classes = AuditEventRepositoryTest.PersistenceTestConfiguration.class)
@Import(AuditEventRepositoryAdapter.class)
@Testcontainers
class AuditEventRepositoryTest {
    private static final DockerImageName POSTGRES_18 = DockerImageName.parse(
                    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938")
            .asCompatibleSubstituteFor("postgres");

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer(POSTGRES_18)
            .withDatabaseName("minduel_audit_event_repository")
            .withUsername("postgres")
            .withPassword("test-only");

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        AuditRepositoryMigrations.migrate(postgres);
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("spring.flyway.locations", AuditEventRepositoryTest::migrationLocations);
        registry.add("spring.flyway.enabled", () -> "false");
    }

    @Autowired
    private AuditEventRepositoryAdapter events;

    @Autowired
    private DataSource dataSource;

    @Test
    void appendsAndQueriesDomainEventsWithoutUpdateSurface() {
        UUID actorId = UUID.randomUUID();
        UUID objectId = UUID.randomUUID();
        UUID correlationId = UUID.randomUUID();
        AuditEvent event = event(UUID.randomUUID(), actorId, objectId, correlationId, OCCURRED);
        events.append(event);
        assertThat(events.findById(event.id(), event.occurredAt())).contains(event);
        assertThat(events.findByCorrelationId(correlationId)).contains(event);
        assertThat(events.findByObject("privacy_request", objectId)).contains(event);
        assertThat(events.findByActor("SYSTEM", actorId)).contains(event);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void actorOutcomeAndMetadataConstraintsAreEnforcedAndMutationsAreRejected() {
        assertInvalid("UNKNOWN", "privacy.request.created", "privacy_request", "accountability", "SUCCESS", "{}");
        assertInvalid("SYSTEM", " ", "privacy_request", "accountability", "SUCCESS", "{}");
        assertInvalid("SYSTEM", "privacy.request.created", "privacy_request", "accountability", "UNKNOWN", "{}");
        assertInvalid("SYSTEM", "privacy.request.created", "privacy_request", "accountability", "SUCCESS", "[]");

        AuditEvent event = events.append(
                event(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), OCCURRED));
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        assertThatThrownBy(() -> jdbc.update("UPDATE minduel.audit_event SET outcome='FAILURE' WHERE id=?", event.id()))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("DELETE FROM minduel.audit_event WHERE id=?", event.id()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void duplicateAndConcurrentCompositeIdentityAreForbidden() throws Exception {
        UUID id = UUID.randomUUID();
        events.append(event(id, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), OCCURRED));
        assertThatThrownBy(() ->
                        events.append(event(id, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), OCCURRED)))
                .isInstanceOf(DataIntegrityViolationException.class);

        UUID concurrentId = UUID.randomUUID();
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> appendAfter(
                    start, event(concurrentId, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), OCCURRED)));
            var second = executor.submit(() -> appendAfter(
                    start, event(concurrentId, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), OCCURRED)));
            start.countDown();
            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void appendOnlyRepositoryHasNoOptimisticUpdatePath() {
        assertThat(AuditEventRepository.class.getDeclaredMethods())
                .extracting(Method::getName)
                .doesNotContain("update", "transition", "delete", "save");
        assertThat(events.append(event(
                                UUID.randomUUID(),
                                UUID.randomUUID(),
                                UUID.randomUUID(),
                                UUID.randomUUID(),
                                OCCURRED.plusSeconds(1)))
                        .outcome())
                .isEqualTo("SUCCESS");
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void primaryQueriesHaveSupportingIndexes() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("SET enable_seqscan = off");
        assertThat(explain(
                        jdbc,
                        "WHERE correlation_id='00000000-0000-0000-0000-000000000001' " + "ORDER BY occurred_at DESC"))
                .contains("correlation_id_occurred_at_idx");
        assertThat(explain(
                        jdbc,
                        "WHERE object_type='privacy_request' "
                                + "AND object_id='00000000-0000-0000-0000-000000000001' "
                                + "ORDER BY occurred_at DESC"))
                .contains("object_type_object_id_occurred_at_idx");
        assertThat(explain(
                        jdbc,
                        "WHERE actor_type='SYSTEM' "
                                + "AND actor_id='00000000-0000-0000-0000-000000000001' "
                                + "ORDER BY occurred_at DESC"))
                .contains("actor_type_actor_id_occurred_at_idx");
        assertThat(explain(jdbc, "ORDER BY occurred_at DESC")).contains("occurred_at_idx");
    }

    @Test
    void repositoryBoundaryExposesOnlyDomainOperations() {
        assertThat(AuditEventRepository.class.getDeclaredMethods())
                .extracting(Method::getName)
                .containsExactlyInAnyOrder("append", "findById", "findByCorrelationId", "findByObject", "findByActor");
        assertThat(AuditEventRepository.class.getDeclaredMethods())
                .allSatisfy(method -> assertThat(method.getReturnType()).isNotEqualTo(AuditEventEntity.class));
    }

    private boolean appendAfter(CountDownLatch start, AuditEvent event) throws InterruptedException {
        start.await();
        try {
            events.append(event);
            return true;
        } catch (DataIntegrityViolationException expected) {
            return false;
        }
    }

    private void assertInvalid(
            String actorType, String action, String objectType, String purpose, String outcome, String metadata) {
        assertThatThrownBy(() -> new JdbcTemplate(dataSource)
                        .update(
                                """
                        INSERT INTO minduel.audit_event
                            (id,actor_type,actor_id,action,object_type,object_id,purpose,outcome,
                             correlation_id,metadata,occurred_at)
                        VALUES (?,?,?,?,?,?,?,?,?,CAST(? AS jsonb),?)
                        """,
                                UUID.randomUUID(),
                                actorType,
                                UUID.randomUUID(),
                                action,
                                objectType,
                                UUID.randomUUID(),
                                purpose,
                                outcome,
                                UUID.randomUUID(),
                                metadata,
                                Timestamp.from(OCCURRED)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private static AuditEvent event(UUID id, UUID actorId, UUID objectId, UUID correlationId, Instant occurredAt) {
        return new AuditEvent(
                id,
                "SYSTEM",
                actorId,
                "privacy.request.created",
                "privacy_request",
                objectId,
                "accountability",
                "SUCCESS",
                correlationId,
                Map.of("source", "test"),
                occurredAt);
    }

    private static String explain(JdbcTemplate jdbc, String predicate) {
        return String.join(
                "\n", jdbc.queryForList("EXPLAIN SELECT * FROM minduel.audit_event " + predicate, String.class));
    }

    private static String migrationLocations() {
        Path current = Path.of("").toAbsolutePath();
        while (current != null) {
            Path application = current.resolve("backend/application/src/main/resources/db/migration");
            if (Files.isDirectory(application)) {
                return "filesystem:" + application.toAbsolutePath().toString().replace('\\', '/')
                        + ",classpath:db/migration";
            }
            current = current.getParent();
        }
        throw new IllegalStateException("Cannot locate application database migrations");
    }

    private static final Instant OCCURRED = Instant.parse("2026-07-18T12:00:00Z");

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @EntityScan(basePackageClasses = AuditEventEntity.class)
    @EnableJpaRepositories(basePackageClasses = SpringDataAuditEventRepository.class)
    static class PersistenceTestConfiguration {}
}
