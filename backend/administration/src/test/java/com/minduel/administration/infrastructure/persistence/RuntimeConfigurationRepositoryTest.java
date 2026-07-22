package com.minduel.administration.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minduel.administration.domain.RuntimeConfiguration;
import com.minduel.administration.domain.RuntimeConfigurationRepository;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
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
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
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
@ContextConfiguration(classes = RuntimeConfigurationRepositoryTest.PersistenceTestConfiguration.class)
@Import(RuntimeConfigurationRepositoryAdapter.class)
@Testcontainers
class RuntimeConfigurationRepositoryTest {
    private static final DockerImageName POSTGRES_18 = DockerImageName.parse(
                    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938")
            .asCompatibleSubstituteFor("postgres");

    @Container
    private static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>(POSTGRES_18)
            .withDatabaseName("minduel_runtime_configuration_repository")
            .withUsername("postgres")
            .withPassword("test-only");

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("spring.flyway.locations", RuntimeConfigurationRepositoryTest::migrationLocations);
    }

    @Autowired
    private RuntimeConfigurationRepositoryAdapter configurations;

    @Autowired
    private DataSource dataSource;

    @Test
    void createsAndQueriesDomainConfigurations() {
        UUID actor = insertAccount();
        RuntimeConfiguration configuration =
                configuration(UUID.randomUUID(), "matchmaking.max_wait_seconds", "PRODUCTION", actor, 0);
        configurations.create(configuration);
        assertThat(configurations.findById(configuration.id())).isPresent();
        assertThat(configurations.findByKeyAndEnvironment("matchmaking.max_wait_seconds", "PRODUCTION"))
                .isPresent();
        assertThat(configurations.findByEnvironment("PRODUCTION"))
                .extracting(RuntimeConfiguration::key)
                .contains("matchmaking.max_wait_seconds");
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void foreignKeyTypedValueSchemaAndEnvironmentConstraintsAreEnforced() {
        UUID actor = insertAccount();
        assertInvalid(
                "matchmaking.max_wait_seconds",
                "{\"type\":\"integer\",\"value\":30}",
                1,
                "PRODUCTION",
                UUID.randomUUID(),
                0);
        assertInvalid(
                " ",
                "{\"type\":\"integer\",\"value\":30}",
                1,
                "PRODUCTION",
                actor,
                0);
        assertInvalid(
                "matchmaking.max_wait_seconds",
                "{\"value\":30}",
                1,
                "PRODUCTION",
                actor,
                0);
        assertInvalid(
                "matchmaking.max_wait_seconds",
                "{\"type\":\"integer\",\"value\":30}",
                0,
                "PRODUCTION",
                actor,
                0);
        assertInvalid(
                "matchmaking.max_wait_seconds",
                "{\"type\":\"integer\",\"value\":30}",
                1,
                "UNKNOWN",
                actor,
                0);
        assertInvalid(
                "matchmaking.max_wait_seconds",
                "{\"type\":\"integer\",\"value\":30}",
                1,
                "PRODUCTION",
                actor,
                -1);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void uniqueKeyEnvironmentAndConcurrentIdentityAreForbidden() throws Exception {
        UUID actor = insertAccount();
        configurations.create(
                configuration(UUID.randomUUID(), "battle.timer.answer_seconds", "STAGING", actor, 0));
        assertThatThrownBy(() -> configurations.create(
                        configuration(UUID.randomUUID(), "battle.timer.answer_seconds", "STAGING", actor, 0)))
                .isInstanceOf(DataIntegrityViolationException.class);

        UUID concurrentId = UUID.randomUUID();
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> createAfter(
                    start,
                    configuration(concurrentId, "battle.timer.discussion_seconds", "LOCAL", actor, 0)));
            var second = executor.submit(() -> createAfter(
                    start,
                    configuration(concurrentId, "battle.timer.discussion_seconds", "LOCAL", actor, 0)));
            start.countDown();
            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void optimisticUpdateAllowsOneWriterAndRejectsStaleOrUntypedValues() throws Exception {
        UUID actor = insertAccount();
        RuntimeConfiguration created = configurations.create(
                configuration(UUID.randomUUID(), "media.e2ee.required", "PRODUCTION", actor, 0));
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> updateAfter(
                    start,
                    created.id(),
                    0,
                    Map.of("type", "boolean", "value", true),
                    1,
                    actor));
            var second = executor.submit(() -> updateAfter(
                    start,
                    created.id(),
                    0,
                    Map.of("type", "boolean", "value", false),
                    1,
                    actor));
            start.countDown();
            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
        assertThat(configurations.update(
                        created.id(), 0, Map.of("type", "boolean", "value", true), 1, actor))
                .isFalse();
        assertThat(configurations.update(
                        created.id(), 1, Map.of("value", true), 1, actor))
                .isFalse();
        RuntimeConfiguration current = configurations.findById(created.id()).orElseThrow();
        assertThat(current.version()).isEqualTo(1);
        assertThat(current.valueJson()).containsKey("type").containsKey("value");
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void primaryQueriesHaveSupportingIndexes() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("SET enable_seqscan = off");
        assertThat(explain(jdbc, "WHERE environment='PRODUCTION' AND key='matchmaking.max_wait_seconds'"))
                .containsAnyOf(
                        "uq_runtime_configuration_key_environment",
                        "idx_runtime_configuration_environment_key");
        assertThat(explain(jdbc, "WHERE environment='PRODUCTION' ORDER BY key"))
                .contains("idx_runtime_configuration_environment_key");
        assertThat(explain(jdbc, "ORDER BY updated_at DESC"))
                .contains("idx_runtime_configuration_updated_at");
    }

    @Test
    void repositoryBoundaryExposesOnlyDomainOperations() {
        assertThat(RuntimeConfigurationRepository.class.getDeclaredMethods())
                .extracting(Method::getName)
                .containsExactlyInAnyOrder(
                        "create",
                        "findById",
                        "findByKeyAndEnvironment",
                        "findByEnvironment",
                        "update");
        assertThat(RuntimeConfigurationRepository.class.getDeclaredMethods())
                .allSatisfy(method -> assertThat(method.getReturnType())
                        .isNotEqualTo(RuntimeConfigurationEntity.class));
    }

    private boolean createAfter(CountDownLatch start, RuntimeConfiguration configuration)
            throws InterruptedException {
        start.await();
        try {
            configurations.create(configuration);
            return true;
        } catch (DataIntegrityViolationException expected) {
            return false;
        }
    }

    private boolean updateAfter(
            CountDownLatch start,
            UUID id,
            long expectedVersion,
            Map<String, Object> valueJson,
            int schemaVersion,
            UUID updatedBy)
            throws InterruptedException {
        start.await();
        return configurations.update(id, expectedVersion, valueJson, schemaVersion, updatedBy);
    }

    private void assertInvalid(
            String key,
            String valueJson,
            int schemaVersion,
            String environment,
            UUID updatedBy,
            long version) {
        assertThatThrownBy(() -> new JdbcTemplate(dataSource).update("""
                        INSERT INTO minduel.runtime_configuration
                            (id,key,value_json,schema_version,version,environment,updated_by,updated_at)
                        VALUES (?,?,CAST(? AS jsonb),?,?,?,?,?)
                        """,
                        UUID.randomUUID(),
                        key,
                        valueJson,
                        schemaVersion,
                        version,
                        environment,
                        updatedBy,
                        UPDATED))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private UUID insertAccount() {
        UUID accountId = UUID.randomUUID();
        new JdbcTemplate(dataSource)
                .update("INSERT INTO minduel.account (id, status) VALUES (?, 'ACTIVE')", accountId);
        return accountId;
    }

    private static RuntimeConfiguration configuration(
            UUID id, String key, String environment, UUID updatedBy, long version) {
        return new RuntimeConfiguration(
                id,
                key,
                Map.of("type", "integer", "value", 30),
                1,
                version,
                environment,
                updatedBy,
                UPDATED);
    }

    private static String explain(JdbcTemplate jdbc, String predicate) {
        return String.join(
                "\n",
                jdbc.queryForList(
                        "EXPLAIN SELECT * FROM minduel.runtime_configuration " + predicate, String.class));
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

    private static final Instant UPDATED = Instant.parse("2026-07-18T12:00:00Z");

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @EntityScan(basePackageClasses = RuntimeConfigurationEntity.class)
    @EnableJpaRepositories(basePackageClasses = SpringDataRuntimeConfigurationRepository.class)
    static class PersistenceTestConfiguration {}
}
