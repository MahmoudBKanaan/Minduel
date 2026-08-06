package com.minduel.analytics.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minduel.analytics.domain.AnalyticsEvent;
import com.minduel.analytics.domain.AnalyticsEventRepository;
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
@ContextConfiguration(classes = AnalyticsEventRepositoryTest.PersistenceTestConfiguration.class)
@Import(AnalyticsEventRepositoryAdapter.class)
@Testcontainers
class AnalyticsEventRepositoryTest {
    private static final DockerImageName POSTGRES_18 = DockerImageName.parse(
                    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938")
            .asCompatibleSubstituteFor("postgres");

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer(POSTGRES_18)
            .withDatabaseName("minduel_analytics_event_repository")
            .withUsername("postgres")
            .withPassword("test-only");

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        AnalyticsRepositoryMigrations.migrate(postgres);
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("spring.flyway.locations", AnalyticsEventRepositoryTest::migrationLocations);
        registry.add("spring.flyway.enabled", () -> "false");
    }

    @Autowired
    private AnalyticsEventRepositoryAdapter events;

    @Autowired
    private DataSource dataSource;

    @Test
    void appendsAndQueriesDomainEvents() {
        UUID pseudonym = UUID.randomUUID();
        AnalyticsEvent event = event(UUID.randomUUID(), pseudonym, "screen.viewed", Map.of("screen", "home"));
        events.append(event);
        assertThat(events.findById(event.id())).contains(event);
        assertThat(events.findByEventName("screen.viewed", OCCURRED.minusSeconds(1)))
                .contains(event);
        assertThat(events.findByPseudonym(pseudonym, OCCURRED.minusSeconds(1))).contains(event);
        assertThat(events.findByConsentClass("OPTIONAL", OCCURRED.minusSeconds(1)))
                .contains(event);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void redactionBoundConsentAndSchemaConstraintsAreEnforced() {
        assertInvalid(" ", 1, "{}", "OPTIONAL", OCCURRED);
        assertInvalid("screen.viewed", 0, "{}", "OPTIONAL", OCCURRED);
        assertInvalid("screen.viewed", 1, "[]", "OPTIONAL", OCCURRED);
        assertInvalid("screen.viewed", 1, "{\"answer\":\"yes\"}", "OPTIONAL", OCCURRED);
        assertInvalid("screen.viewed", 1, "{\"vector\":[0.1]}", "OPTIONAL", OCCURRED);
        assertInvalid("screen.viewed", 1, "{\"reportNote\":\"x\"}", "OPTIONAL", OCCURRED);
        assertInvalid("screen.viewed", 1, "{}", "UNKNOWN", OCCURRED);
        String oversized = "{\"blob\":\"" + "a".repeat(9000) + "\"}";
        assertInvalid("screen.viewed", 1, oversized, "OPTIONAL", OCCURRED);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void duplicateAndConcurrentIdentityAreForbidden() throws Exception {
        UUID id = UUID.randomUUID();
        events.append(event(id, UUID.randomUUID(), "match.started", Map.of("mode", "random")));
        assertThatThrownBy(() -> events.append(event(id, UUID.randomUUID(), "match.started", Map.of("mode", "canvas"))))
                .isInstanceOf(DataIntegrityViolationException.class);

        UUID concurrentId = UUID.randomUUID();
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(
                    () -> appendAfter(start, event(concurrentId, UUID.randomUUID(), "app.opened", Map.of("v", "1"))));
            var second = executor.submit(
                    () -> appendAfter(start, event(concurrentId, UUID.randomUUID(), "app.opened", Map.of("v", "2"))));
            start.countDown();
            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
    }

    @Test
    void appendOnlyRepositoryHasNoOptimisticUpdatePath() {
        assertThat(AnalyticsEventRepository.class.getDeclaredMethods())
                .extracting(Method::getName)
                .doesNotContain("update", "transition", "delete", "save");
        assertThat(events.append(event(UUID.randomUUID(), null, "consent.shown", Map.of("policy", "v1")))
                        .consentClass())
                .isEqualTo("OPTIONAL");
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void primaryQueriesHaveSupportingIndexes() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("SET enable_seqscan = off");
        assertThat(explain(jdbc, "WHERE event_name='screen.viewed' ORDER BY occurred_at DESC"))
                .contains("idx_analytics_event_name_occurred");
        assertThat(explain(
                        jdbc,
                        "WHERE account_pseudonym='00000000-0000-0000-0000-000000000001' "
                                + "ORDER BY occurred_at DESC"))
                .contains("idx_analytics_event_pseudonym_occurred");
        assertThat(explain(jdbc, "WHERE consent_class='OPTIONAL' ORDER BY occurred_at DESC"))
                .contains("idx_analytics_event_consent_occurred");
        assertThat(explain(jdbc, "ORDER BY occurred_at DESC")).contains("idx_analytics_event_occurred_at");
    }

    @Test
    void repositoryBoundaryExposesOnlyDomainOperations() {
        assertThat(AnalyticsEventRepository.class.getDeclaredMethods())
                .extracting(Method::getName)
                .containsExactlyInAnyOrder(
                        "append", "findById", "findByEventName", "findByPseudonym", "findByConsentClass");
        assertThat(AnalyticsEventRepository.class.getDeclaredMethods())
                .allSatisfy(method -> assertThat(method.getReturnType()).isNotEqualTo(AnalyticsEventEntity.class));
    }

    private boolean appendAfter(CountDownLatch start, AnalyticsEvent event) throws InterruptedException {
        start.await();
        try {
            events.append(event);
            return true;
        } catch (DataIntegrityViolationException expected) {
            return false;
        }
    }

    private void assertInvalid(
            String eventName, int schemaVersion, String payload, String consentClass, Instant occurredAt) {
        assertThatThrownBy(() -> new JdbcTemplate(dataSource)
                        .update(
                                """
                        INSERT INTO minduel.analytics_event
                            (id,account_pseudonym,event_name,schema_version,payload_json,consent_class,occurred_at)
                        VALUES (?,?,?,?,CAST(? AS jsonb),?,?)
                        """,
                                UUID.randomUUID(),
                                null,
                                eventName,
                                schemaVersion,
                                payload,
                                consentClass,
                                Timestamp.from(occurredAt)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private static AnalyticsEvent event(UUID id, UUID pseudonym, String name, Map<String, Object> payload) {
        return new AnalyticsEvent(id, pseudonym, name, 1, payload, "OPTIONAL", OCCURRED);
    }

    private static String explain(JdbcTemplate jdbc, String predicate) {
        return String.join(
                "\n", jdbc.queryForList("EXPLAIN SELECT * FROM minduel.analytics_event " + predicate, String.class));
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
    @EntityScan(basePackageClasses = AnalyticsEventEntity.class)
    @EnableJpaRepositories(basePackageClasses = SpringDataAnalyticsEventRepository.class)
    static class PersistenceTestConfiguration {}
}
