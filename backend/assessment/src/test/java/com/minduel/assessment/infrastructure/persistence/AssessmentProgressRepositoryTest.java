package com.minduel.assessment.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minduel.assessment.domain.AssessmentProgress;
import com.minduel.assessment.domain.AssessmentProgressRepository;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Arrays;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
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
@ContextConfiguration(classes = AffinityDimensionRepositoryTest.PersistenceTestConfiguration.class)
@Import(AssessmentProgressRepositoryAdapter.class)
@Testcontainers
class AssessmentProgressRepositoryTest {
    private static final DockerImageName POSTGRES_18 = DockerImageName.parse(
                    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938")
            .asCompatibleSubstituteFor("postgres");

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer(POSTGRES_18)
            .withDatabaseName("minduel_assessment_progress_repository")
            .withUsername("postgres")
            .withPassword("test-only");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        AssessmentRepositoryMigrations.migrate(postgres, migrationLocations());
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("spring.flyway.locations", AssessmentProgressRepositoryTest::migrationLocations);
    }

    @Autowired
    private AssessmentProgressRepositoryAdapter progress;

    @Autowired
    private DataSource dataSource;

    @Test
    void insertsFindsAdvancesAndCompletesOwnedProgress() {
        OwnerVersion ownerVersion = insertOwnerVersion();
        AssessmentProgress initial = progress.create(state(ownerVersion, UUID.randomUUID()));

        assertThat(progress.findActive(ownerVersion.accountId(), ownerVersion.versionId()))
                .contains(initial);
        assertThat(progress.advance(
                        initial.id(), ownerVersion.accountId(), 0, 1, 10, Instant.parse("2026-07-18T12:10:00Z")))
                .isTrue();
        assertThat(progress.complete(
                        initial.id(), ownerVersion.accountId(), 1, 2, Instant.parse("2026-07-18T12:20:00Z")))
                .isTrue();
        assertThat(progress.findActive(ownerVersion.accountId(), ownerVersion.versionId()))
                .isEmpty();
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void foreignKeyStatusOrdinalRevisionAndCompletionConstraintsAreEnforced() {
        OwnerVersion ownerVersion = insertOwnerVersion();
        assertInvalid(UUID.randomUUID(), ownerVersion.versionId(), "IN_PROGRESS", 0, 0, 0, null);
        assertInvalid(ownerVersion.accountId(), UUID.randomUUID(), "IN_PROGRESS", 0, 0, 0, null);
        assertInvalid(ownerVersion.accountId(), ownerVersion.versionId(), "UNKNOWN", 0, 0, 0, null);
        assertInvalid(ownerVersion.accountId(), ownerVersion.versionId(), "IN_PROGRESS", 101, 0, 0, null);
        assertInvalid(ownerVersion.accountId(), ownerVersion.versionId(), "IN_PROGRESS", 0, -1, 0, null);
        assertInvalid(ownerVersion.accountId(), ownerVersion.versionId(), "IN_PROGRESS", 0, 0, -1, null);
        assertInvalid(ownerVersion.accountId(), ownerVersion.versionId(), "COMPLETED", 100, 1, 1, null);
        assertInvalid(
                ownerVersion.accountId(),
                ownerVersion.versionId(),
                "IN_PROGRESS",
                10,
                1,
                1,
                Instant.parse("2026-07-18T12:20:00Z"));
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void duplicateActiveAccountVersionIsForbiddenButHistoryIsRetained() {
        OwnerVersion ownerVersion = insertOwnerVersion();
        AssessmentProgress first = progress.create(state(ownerVersion, UUID.randomUUID()));

        assertThatThrownBy(() -> progress.create(state(ownerVersion, UUID.randomUUID())))
                .isInstanceOf(DataIntegrityViolationException.class);
        progress.complete(first.id(), ownerVersion.accountId(), 0, 1, Instant.parse("2026-07-18T12:20:00Z"));
        assertThat(progress.create(state(ownerVersion, UUID.randomUUID()))).isNotNull();
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentDuplicateActiveProgressPermitsExactlyOneWinner() throws Exception {
        OwnerVersion ownerVersion = insertOwnerVersion();
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> attemptCreate(start, ownerVersion));
            var second = executor.submit(() -> attemptCreate(start, ownerVersion));
            start.countDown();
            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentExpectedRevisionAdvancePermitsExactlyOneWinner() throws Exception {
        OwnerVersion ownerVersion = insertOwnerVersion();
        AssessmentProgress initial = progress.create(state(ownerVersion, UUID.randomUUID()));
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> advanceAfter(start, initial, 10));
            var second = executor.submit(() -> advanceAfter(start, initial, 20));
            start.countDown();
            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
    }

    @Test
    void activeOwnerVersionQueryUsesPartialUniqueIndex() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("SET LOCAL enable_seqscan = off");
        String plan = String.join(
                "\n",
                jdbc.queryForList(
                        "EXPLAIN SELECT * FROM minduel.assessment_progress "
                                + "WHERE account_id='00000000-0000-0000-0000-000000000001'::uuid "
                                + "AND assessment_version_id='00000000-0000-0000-0000-000000000001'::uuid AND status='IN_PROGRESS'",
                        String.class));
        assertThat(plan).contains("uq_assessment_progress_active_account_version");
    }

    @Test
    void repositoryExposesRevisionGuardedCommandsInsteadOfGenericUpdates() {
        assertThat(Arrays.stream(AssessmentProgressRepository.class.getMethods())
                        .map(Method::getName))
                .contains("create", "findActive", "advance", "complete")
                .doesNotContain("update", "save", "delete", "findAll");
    }

    private boolean attemptCreate(CountDownLatch start, OwnerVersion ownerVersion) throws InterruptedException {
        start.await();
        try {
            progress.create(state(ownerVersion, UUID.randomUUID()));
            return true;
        } catch (DataIntegrityViolationException expected) {
            return false;
        }
    }

    private boolean advanceAfter(CountDownLatch start, AssessmentProgress initial, int ordinal)
            throws InterruptedException {
        start.await();
        return progress.advance(
                initial.id(), initial.accountId(), 0, 1, ordinal, Instant.parse("2026-07-18T12:10:00Z"));
    }

    private void assertInvalid(
            UUID accountId,
            UUID versionId,
            String status,
            int ordinal,
            long clientRevision,
            long serverRevision,
            Instant completedAt) {
        assertThatThrownBy(() -> new JdbcTemplate(dataSource)
                        .update(
                                """
                        INSERT INTO minduel.assessment_progress
                            (id, account_id, assessment_version_id, status, last_ordinal,
                             client_revision, server_revision, started_at, updated_at, completed_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                                UUID.randomUUID(),
                                accountId,
                                versionId,
                                status,
                                ordinal,
                                clientRevision,
                                serverRevision,
                                Timestamp.from(Instant.parse("2026-07-18T12:00:00Z")),
                                Timestamp.from(Instant.parse("2026-07-18T12:00:00Z")),
                                completedAt == null ? null : Timestamp.from(completedAt)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private OwnerVersion insertOwnerVersion() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        UUID accountId = UUID.randomUUID();
        jdbc.update("INSERT INTO minduel.account (id, status) VALUES (?, 'ACTIVE')", accountId);
        UUID versionId = UUID.randomUUID();
        jdbc.update(
                """
                INSERT INTO minduel.assessment_version
                    (id, semantic_version, lifecycle, expected_items, algorithm_version, content_hash, created_at)
                VALUES (?, ?, 'DRAFT', 100, 'affinity-v1', ?, ?)
                """,
                versionId,
                versionId.toString().substring(0, 30),
                "a".repeat(64),
                Timestamp.from(Instant.parse("2026-07-18T12:00:00Z")));
        return new OwnerVersion(accountId, versionId);
    }

    private static AssessmentProgress state(OwnerVersion ownerVersion, UUID id) {
        Instant started = Instant.parse("2026-07-18T12:00:00Z");
        return new AssessmentProgress(
                id, ownerVersion.accountId(), ownerVersion.versionId(), "IN_PROGRESS", 0, 0, 0, started, started, null);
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

    private record OwnerVersion(UUID accountId, UUID versionId) {}
}
