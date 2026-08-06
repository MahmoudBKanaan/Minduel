package com.minduel.audit.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minduel.audit.domain.OutboxEvent;
import com.minduel.audit.domain.OutboxEventRepository;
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
@ContextConfiguration(classes = OutboxEventRepositoryTest.PersistenceTestConfiguration.class)
@Import(OutboxEventRepositoryAdapter.class)
@Testcontainers
class OutboxEventRepositoryTest {
    private static final DockerImageName POSTGRES_18 = DockerImageName.parse(
                    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938")
            .asCompatibleSubstituteFor("postgres");

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer(POSTGRES_18)
            .withDatabaseName("minduel_outbox_event_repository")
            .withUsername("postgres")
            .withPassword("test-only");

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        AuditRepositoryMigrations.migrate(postgres);
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("spring.flyway.locations", OutboxEventRepositoryTest::migrationLocations);
        registry.add("spring.flyway.enabled", () -> "false");
    }

    @Autowired
    private OutboxEventRepositoryAdapter events;

    @Autowired
    private DataSource dataSource;

    @Test
    void enqueuesAndQueriesUnpublishedDomainEvents() {
        UUID aggregateId = UUID.randomUUID();
        OutboxEvent event = event(UUID.randomUUID(), aggregateId, Map.of("battleId", aggregateId.toString()));
        events.enqueue(event);
        assertThat(events.findById(event.id())).contains(event);
        assertThat(events.findUnpublishedAvailable(AVAILABLE)).contains(event);
        assertThat(events.findByAggregate("battle", aggregateId)).containsExactly(event);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void redactionTimeAndAttemptsConstraintsAreEnforced() {
        UUID aggregateId = UUID.randomUUID();
        assertInvalid(" ", aggregateId, "battle.result.ready", "{}", CREATED, AVAILABLE, null, 0, null);
        assertInvalid("battle", aggregateId, " ", "{}", CREATED, AVAILABLE, null, 0, null);
        assertInvalid(
                "battle",
                aggregateId,
                "battle.result.ready",
                "{\"email\":\"x@example.com\"}",
                CREATED,
                AVAILABLE,
                null,
                0,
                null);
        assertInvalid(
                "battle", aggregateId, "battle.result.ready", "{}", CREATED, CREATED.minusSeconds(1), null, 0, null);
        assertInvalid("battle", aggregateId, "battle.result.ready", "{}", CREATED, AVAILABLE, null, -1, null);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void duplicateAndConcurrentIdentityAreForbidden() throws Exception {
        UUID id = UUID.randomUUID();
        events.enqueue(event(id, UUID.randomUUID(), Map.of("k", "v")));
        assertThatThrownBy(() -> events.enqueue(event(id, UUID.randomUUID(), Map.of("k", "v2"))))
                .isInstanceOf(DataIntegrityViolationException.class);

        UUID concurrentId = UUID.randomUUID();
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(
                    () -> enqueueAfter(start, event(concurrentId, UUID.randomUUID(), Map.of("a", "1"))));
            var second = executor.submit(
                    () -> enqueueAfter(start, event(concurrentId, UUID.randomUUID(), Map.of("a", "2"))));
            start.countDown();
            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void optimisticPublishAllowsOneWriterAndFailureIncrementsAttempts() throws Exception {
        OutboxEvent concurrent = events.enqueue(event(UUID.randomUUID(), UUID.randomUUID(), Map.of("x", "1")));
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> publishAfter(start, concurrent.id(), PUBLISHED));
            var second = executor.submit(() -> publishAfter(start, concurrent.id(), PUBLISHED.plusSeconds(1)));
            start.countDown();
            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
        assertThat(events.markPublished(concurrent.id(), PUBLISHED.plusSeconds(2)))
                .isFalse();
        assertThat(events.recordFailure(concurrent.id(), AVAILABLE.plusSeconds(30), "DELIVERY_FAILED"))
                .isFalse();

        OutboxEvent failing = events.enqueue(event(UUID.randomUUID(), UUID.randomUUID(), Map.of("y", "2")));
        assertThat(events.recordFailure(failing.id(), AVAILABLE.plusSeconds(60), "TIMEOUT"))
                .isTrue();
        OutboxEvent reloaded = events.findById(failing.id()).orElseThrow();
        assertThat(reloaded.attempts()).isEqualTo(1);
        assertThat(reloaded.lastErrorCode()).isEqualTo("TIMEOUT");
        assertThat(events.markPublished(failing.id(), PUBLISHED)).isTrue();
        assertThat(events.findUnpublishedAvailable(AVAILABLE.plusSeconds(120)))
                .extracting(OutboxEvent::id)
                .doesNotContain(failing.id());
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void primaryQueriesHaveSupportingIndexes() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("SET enable_seqscan = off");
        assertThat(explain(
                        jdbc,
                        "WHERE published_at IS NULL AND available_at <= CURRENT_TIMESTAMP " + "ORDER BY available_at"))
                .contains("idx_outbox_event_unpublished_available");
        assertThat(explain(
                        jdbc,
                        "WHERE aggregate_type='battle' "
                                + "AND aggregate_id='00000000-0000-0000-0000-000000000001' "
                                + "ORDER BY created_at DESC"))
                .contains("idx_outbox_event_aggregate");
    }

    @Test
    void repositoryBoundaryExposesOnlyDomainOperations() {
        assertThat(OutboxEventRepository.class.getDeclaredMethods())
                .extracting(Method::getName)
                .containsExactlyInAnyOrder(
                        "enqueue",
                        "findById",
                        "findUnpublishedAvailable",
                        "findByAggregate",
                        "markPublished",
                        "recordFailure");
        assertThat(OutboxEventRepository.class.getDeclaredMethods())
                .allSatisfy(method -> assertThat(method.getReturnType()).isNotEqualTo(OutboxEventEntity.class));
    }

    private boolean enqueueAfter(CountDownLatch start, OutboxEvent event) throws InterruptedException {
        start.await();
        try {
            events.enqueue(event);
            return true;
        } catch (DataIntegrityViolationException expected) {
            return false;
        }
    }

    private boolean publishAfter(CountDownLatch start, UUID id, Instant publishedAt) throws InterruptedException {
        start.await();
        return events.markPublished(id, publishedAt);
    }

    private void assertInvalid(
            String aggregateType,
            UUID aggregateId,
            String eventType,
            String payloadJson,
            Instant createdAt,
            Instant availableAt,
            Instant publishedAt,
            int attempts,
            String lastErrorCode) {
        assertThatThrownBy(() -> new JdbcTemplate(dataSource)
                        .update(
                                """
                        INSERT INTO minduel.outbox_event
                            (id,aggregate_type,aggregate_id,event_type,payload_json,
                             created_at,available_at,published_at,attempts,last_error_code)
                        VALUES (?,?,?,?,CAST(? AS jsonb),?,?,?,?,?)
                        """,
                                UUID.randomUUID(),
                                aggregateType,
                                aggregateId,
                                eventType,
                                payloadJson,
                                Timestamp.from(createdAt),
                                Timestamp.from(availableAt),
                                publishedAt == null ? null : Timestamp.from(publishedAt),
                                attempts,
                                lastErrorCode))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private static OutboxEvent event(UUID id, UUID aggregateId, Map<String, Object> payload) {
        return new OutboxEvent(
                id, "battle", aggregateId, "battle.result.ready", payload, CREATED, AVAILABLE, null, 0, null);
    }

    private static String explain(JdbcTemplate jdbc, String predicate) {
        return String.join(
                "\n", jdbc.queryForList("EXPLAIN SELECT * FROM minduel.outbox_event " + predicate, String.class));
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

    private static final Instant CREATED = Instant.parse("2026-07-18T12:00:00Z");
    private static final Instant AVAILABLE = CREATED;
    private static final Instant PUBLISHED = CREATED.plusSeconds(5);

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @EntityScan(basePackageClasses = OutboxEventEntity.class)
    @EnableJpaRepositories(basePackageClasses = SpringDataOutboxEventRepository.class)
    static class PersistenceTestConfiguration {}
}
