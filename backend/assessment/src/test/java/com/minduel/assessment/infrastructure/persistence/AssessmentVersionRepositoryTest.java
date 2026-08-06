package com.minduel.assessment.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minduel.assessment.domain.AssessmentVersion;
import com.minduel.assessment.domain.AssessmentVersionRepository;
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
import org.junit.jupiter.api.BeforeEach;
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
@Import(AssessmentVersionRepositoryAdapter.class)
@Testcontainers
class AssessmentVersionRepositoryTest {
    private static final DockerImageName POSTGRES_18 = DockerImageName.parse(
                    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938")
            .asCompatibleSubstituteFor("postgres");

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer(POSTGRES_18)
            .withDatabaseName("minduel_assessment_version_repository")
            .withUsername("postgres")
            .withPassword("test-only");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        AssessmentRepositoryMigrations.migrate(postgres, migrationLocations());
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("spring.flyway.locations", AssessmentVersionRepositoryTest::migrationLocations);
    }

    @Autowired
    private AssessmentVersionRepositoryAdapter versions;

    @Autowired
    private DataSource dataSource;

    @BeforeEach
    void clearCommittedRows() {
        new JdbcTemplate(dataSource).execute("TRUNCATE TABLE minduel.assessment_version CASCADE");
    }

    @Test
    void insertsFindsAndActivatesAProductionAssessmentVersion() {
        UUID approver = insertAccount();
        AssessmentVersion draft = versions.create(draft(UUID.randomUUID(), "1.0.0", 100));
        Instant publishedAt = Instant.parse("2026-07-18T13:00:00Z");

        assertThat(versions.findBySemanticVersion("1.0.0")).contains(draft);
        assertThat(versions.activate(draft.id(), "DRAFT", approver, publishedAt))
                .isTrue();
        assertThat(versions.findActive()).singleElement().satisfies(active -> {
            assertThat(active.expectedItems()).isEqualTo(100);
            assertThat(active.approvedBy()).isEqualTo(approver);
            assertThat(active.publishedAt()).isEqualTo(publishedAt);
        });
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void lifecycleItemApprovalHashAndPublicationConstraintsAreEnforced() {
        UUID approver = insertAccount();
        assertInvalid("ACTIVE", 99, approver, "a".repeat(64), null);
        assertInvalid("ACTIVE", 100, null, "a".repeat(64), Instant.parse("2026-07-18T13:00:00Z"));
        assertInvalid("UNKNOWN", 100, null, "a".repeat(64), null);
        assertInvalid("DRAFT", 100, null, "invalid", null);
        assertInvalid("DRAFT", 0, null, "a".repeat(64), null);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void duplicateSemanticVersionIsForbidden() {
        versions.create(draft(UUID.randomUUID(), "1.0.0", 100));

        assertThatThrownBy(() -> versions.create(draft(UUID.randomUUID(), "1.0.0", 100)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentDuplicateSemanticVersionPermitsExactlyOneWinner() throws Exception {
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
    void expectedLifecycleActivationPermitsExactlyOneConcurrentWinner() throws Exception {
        UUID approver = insertAccount();
        AssessmentVersion draft = versions.create(draft(UUID.randomUUID(), "2.0.0", 100));
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> activateAfter(start, draft.id(), approver));
            var second = executor.submit(() -> activateAfter(start, draft.id(), approver));
            start.countDown();
            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
    }

    @Test
    void primaryLifecycleQueryUsesIndex() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("SET LOCAL enable_seqscan = off");
        String plan = String.join(
                "\n",
                jdbc.queryForList(
                        "EXPLAIN SELECT * FROM minduel.assessment_version "
                                + "WHERE lifecycle='ACTIVE' ORDER BY published_at DESC",
                        String.class));
        assertThat(plan).contains("idx_assessment_version_lifecycle");
    }

    @Test
    void repositoryExposesExpectedStateTransitionInsteadOfGenericUpdates() {
        assertThat(Arrays.stream(AssessmentVersionRepository.class.getMethods()).map(Method::getName))
                .contains("create", "findBySemanticVersion", "findActive", "activate")
                .doesNotContain("update", "save", "delete", "findAll");
    }

    private boolean attemptCreate(CountDownLatch start) throws InterruptedException {
        start.await();
        try {
            versions.create(draft(UUID.randomUUID(), "shared-version", 100));
            return true;
        } catch (DataIntegrityViolationException expected) {
            return false;
        }
    }

    private boolean activateAfter(CountDownLatch start, UUID id, UUID approver) throws InterruptedException {
        start.await();
        return versions.activate(id, "DRAFT", approver, Instant.parse("2026-07-18T13:00:00Z"));
    }

    private void assertInvalid(String lifecycle, int items, UUID approver, String hash, Instant publishedAt) {
        assertThatThrownBy(() -> new JdbcTemplate(dataSource)
                        .update(
                                """
                        INSERT INTO minduel.assessment_version
                            (id, semantic_version, lifecycle, expected_items, algorithm_version,
                             content_hash, approved_by, published_at, created_at)
                        VALUES (?, ?, ?, ?, 'affinity-v1', ?, ?, ?, ?)
                        """,
                                UUID.randomUUID(),
                                UUID.randomUUID().toString(),
                                lifecycle,
                                items,
                                hash,
                                approver,
                                publishedAt == null ? null : Timestamp.from(publishedAt),
                                Timestamp.from(Instant.parse("2026-07-18T12:00:00Z"))))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private UUID insertAccount() {
        UUID id = UUID.randomUUID();
        new JdbcTemplate(dataSource).update("INSERT INTO minduel.account (id, status) VALUES (?, 'ACTIVE')", id);
        return id;
    }

    private static AssessmentVersion draft(UUID id, String semanticVersion, int expectedItems) {
        return new AssessmentVersion(
                id,
                semanticVersion,
                "DRAFT",
                expectedItems,
                "affinity-v1",
                "a".repeat(64),
                null,
                null,
                Instant.parse("2026-07-18T12:00:00Z"));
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
}
