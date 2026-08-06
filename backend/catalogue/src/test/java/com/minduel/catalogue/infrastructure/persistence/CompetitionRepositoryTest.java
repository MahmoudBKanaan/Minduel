package com.minduel.catalogue.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minduel.catalogue.domain.Competition;
import com.minduel.catalogue.domain.CompetitionRepository;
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
@ContextConfiguration(classes = CompetitionRepositoryTest.PersistenceTestConfiguration.class)
@Import(CompetitionRepositoryAdapter.class)
@Testcontainers
class CompetitionRepositoryTest {
    private static final DockerImageName POSTGRES_18 = DockerImageName.parse(
                    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938")
            .asCompatibleSubstituteFor("postgres");

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer(POSTGRES_18)
            .withDatabaseName("minduel_competition_repository")
            .withUsername("postgres")
            .withPassword("test-only");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        CatalogueRepositoryMigrations.migrate(postgres, migrationLocations());
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("spring.flyway.locations", CompetitionRepositoryTest::migrationLocations);
        registry.add("spring.flyway.enabled", () -> false);
    }

    @Autowired
    private CompetitionRepositoryAdapter competitions;

    @Autowired
    private DataSource dataSource;

    @Test
    void insertsFindsAndListsActiveCompetitionIdentities() {
        String suffix = UUID.randomUUID().toString();
        String olderKey = "story-" + suffix;
        Competition older = competitions.create(competition(UUID.randomUUID(), olderKey, "12:00:00Z"));
        Competition newer = competitions.create(competition(UUID.randomUUID(), "rapid-" + suffix, "12:01:00Z"));

        assertThat(competitions.findByStableKey(olderKey)).contains(older);
        assertThat(competitions.findActive()).extracting(Competition::id).contains(newer.id(), older.id());
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void stableKeyAndRetirementTimestampConstraintsAreEnforced() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        assertThatThrownBy(() -> jdbc.update(
                        """
                        INSERT INTO minduel.competition (id, stable_key, created_at)
                        VALUES (?, ' ', ?)
                        """, UUID.randomUUID(), java.sql.Timestamp.from(Instant.parse("2026-07-18T12:00:00Z"))))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update(
                        """
                        INSERT INTO minduel.competition (id, stable_key, created_at, retired_at)
                        VALUES (?, 'invalid-retirement', ?, ?)
                        """,
                        UUID.randomUUID(),
                        java.sql.Timestamp.from(Instant.parse("2026-07-18T12:00:00Z")),
                        java.sql.Timestamp.from(Instant.parse("2026-07-18T11:59:00Z"))))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void duplicateStableKeyIsForbidden() {
        String key = "duplicate-" + UUID.randomUUID();
        competitions.create(competition(UUID.randomUUID(), key, "12:00:00Z"));
        assertThatThrownBy(() -> competitions.create(competition(UUID.randomUUID(), key, "12:01:00Z")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentDuplicateStableKeyPermitsExactlyOneWinner() throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> attemptCreate(start));
            var second = executor.submit(() -> attemptCreate(start));
            start.countDown();
            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentRetirementPermitsExactlyOneWinner() throws Exception {
        Competition active =
                competitions.create(competition(UUID.randomUUID(), "retire-" + UUID.randomUUID(), "12:00:00Z"));
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> retireAfter(start, active));
            var second = executor.submit(() -> retireAfter(start, active));
            start.countDown();
            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
        assertThat(competitions.findActive()).extracting(Competition::id).doesNotContain(active.id());
    }

    @Test
    void primaryQueriesUseStableAndActiveIndexes() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("SET LOCAL enable_seqscan = off");
        String stablePlan = explain(jdbc, "WHERE stable_key='story-exchange'");
        String activePlan = explain(jdbc, "WHERE retired_at IS NULL ORDER BY created_at DESC");
        assertThat(stablePlan).contains("uq_competition_stable_key");
        assertThat(activePlan).contains("idx_competition_active_created");
    }

    @Test
    void repositoryExposesLifecycleCommandsInsteadOfGenericUpdates() {
        assertThat(Arrays.stream(CompetitionRepository.class.getMethods()).map(Method::getName))
                .contains("create", "findByStableKey", "findActive", "retire")
                .doesNotContain("update", "save", "delete", "findAll");
    }

    private boolean attemptCreate(CountDownLatch start) throws InterruptedException {
        start.await();
        try {
            competitions.create(competition(UUID.randomUUID(), "shared-key", "12:00:00Z"));
            return true;
        } catch (DataIntegrityViolationException expected) {
            return false;
        }
    }

    private boolean retireAfter(CountDownLatch start, Competition active) throws InterruptedException {
        start.await();
        return competitions.retire(active.id(), Instant.parse("2026-07-18T13:00:00Z"));
    }

    private static String explain(JdbcTemplate jdbc, String predicate) {
        return String.join(
                "\n", jdbc.queryForList("EXPLAIN SELECT * FROM minduel.competition " + predicate, String.class));
    }

    private static Competition competition(UUID id, String stableKey, String time) {
        return new Competition(id, stableKey, Instant.parse("2026-07-18T" + time), null);
    }

    private static String migrationLocations() {
        Path current = Path.of("").toAbsolutePath();
        while (current != null) {
            Path application = current.resolve("backend/application/src/main/resources/db/migration");
            Path identity = current.resolve("backend/identity/src/main/resources/db/migration");
            if (Files.isDirectory(application) && Files.isDirectory(identity)) {
                return locations(application, identity);
            }
            application = current.resolve("application/src/main/resources/db/migration");
            identity = current.resolve("identity/src/main/resources/db/migration");
            if (Files.isDirectory(application) && Files.isDirectory(identity)) {
                return locations(application, identity);
            }
            current = current.getParent();
        }
        throw new IllegalStateException("Cannot locate prerequisite database migrations");
    }

    private static String locations(Path application, Path identity) {
        return "filesystem:" + application.toAbsolutePath().toString().replace('\\', '/')
                + ",filesystem:" + identity.toAbsolutePath().toString().replace('\\', '/')
                + ",classpath:db/migration";
    }

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @EntityScan(basePackageClasses = CompetitionEntity.class)
    @EnableJpaRepositories(basePackageClasses = SpringDataCompetitionRepository.class)
    static class PersistenceTestConfiguration {}
}
