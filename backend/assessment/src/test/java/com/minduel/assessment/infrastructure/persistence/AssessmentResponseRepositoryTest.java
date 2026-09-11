package com.minduel.assessment.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minduel.assessment.domain.AssessmentResponse;
import com.minduel.assessment.domain.AssessmentResponseRepository;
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
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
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
@Import(AssessmentResponseRepositoryAdapter.class)
@Testcontainers
class AssessmentResponseRepositoryTest {
    private static final DockerImageName POSTGRES_18 = DockerImageName.parse(
                    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938")
            .asCompatibleSubstituteFor("postgres");

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer(POSTGRES_18)
            .withDatabaseName("minduel_assessment_response_repository")
            .withUsername("postgres")
            .withPassword("test-only");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        AssessmentRepositoryMigrations.migrate(postgres, migrationLocations());
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("spring.flyway.locations", AssessmentResponseRepositoryTest::migrationLocations);
    }

    @Autowired
    private AssessmentResponseRepositoryAdapter responses;

    @Autowired
    private DataSource dataSource;

    @Test
    void insertsAndFindsResponseByItemAndIdempotencyCommand() {
        Catalogue catalogue = insertCatalogue();
        AssessmentResponse response = response(catalogue, catalogue.firstItemId(), UUID.randomUUID());
        responses.create(response);

        assertThat(responses.findByProgressAndItem(catalogue.progressId(), catalogue.firstItemId()))
                .contains(response);
        assertThat(responses.findByProgressAndClientCommand(catalogue.progressId(), response.clientCommandId()))
                .contains(response);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void foreignKeyAnswerTimestampActiveProgressAndVersionScopeConstraintsAreEnforced() {
        Catalogue catalogue = insertCatalogue();
        assertInvalid(UUID.randomUUID(), catalogue.firstItemId(), (short) 1, Instant.parse("2026-07-18T12:00:00Z"));
        assertInvalid(catalogue.progressId(), UUID.randomUUID(), (short) 1, Instant.parse("2026-07-18T12:00:00Z"));
        assertInvalid(
                catalogue.progressId(), catalogue.firstItemId(), (short) 0, Instant.parse("2026-07-18T12:00:00Z"));
        assertInvalid(
                catalogue.progressId(), catalogue.firstItemId(), (short) 1, Instant.parse("2026-07-18T11:59:00Z"));

        Catalogue other = insertCatalogue();
        assertInvalid(catalogue.progressId(), other.firstItemId(), (short) 1, Instant.parse("2026-07-18T12:00:00Z"));
        completeProgress(catalogue.progressId());
        assertInvalid(
                catalogue.progressId(), catalogue.secondItemId(), (short) -1, Instant.parse("2026-07-18T12:00:00Z"));
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void duplicateProgressItemAndClientCommandAreForbidden() {
        Catalogue catalogue = insertCatalogue();
        UUID commandId = UUID.randomUUID();
        responses.create(response(catalogue, catalogue.firstItemId(), commandId));

        assertThatThrownBy(() -> responses.create(response(catalogue, catalogue.firstItemId(), UUID.randomUUID())))
                .isInstanceOfAny(DataAccessException.class, ConstraintViolationException.class);
        assertThatThrownBy(() -> responses.create(response(catalogue, catalogue.secondItemId(), commandId)))
                .isInstanceOfAny(DataAccessException.class, ConstraintViolationException.class);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentDuplicateProgressItemPermitsExactlyOneWinner() throws Exception {
        Catalogue catalogue = insertCatalogue();
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> attemptCreate(start, catalogue));
            var second = executor.submit(() -> attemptCreate(start, catalogue));
            start.countDown();
            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void timestampCompareAndSetPermitsExactlyOneRevisionWinner() throws Exception {
        Catalogue catalogue = insertCatalogue();
        AssessmentResponse initial = responses.create(response(catalogue, catalogue.firstItemId(), UUID.randomUUID()));
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> reviseAfter(start, initial, (short) 1));
            var second = executor.submit(() -> reviseAfter(start, initial, (short) -1));
            start.countDown();
            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
    }

    @Test
    void primaryQueriesUseBothUniqueIndexes() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("SET LOCAL enable_seqscan = off");
        assertThat(explain(jdbc, "item_id")).contains("uq_assessment_response_progress_item");
        assertThat(explain(jdbc, "client_command_id")).contains("uq_assessment_response_progress_command");
    }

    @Test
    void repositoryExposesTimestampGuardedDomainCommandsOnly() {
        assertThat(Arrays.stream(AssessmentResponseRepository.class.getMethods())
                        .map(Method::getName))
                .contains("create", "findByProgressAndItem", "findByProgressAndClientCommand", "revise")
                .doesNotContain("update", "save", "delete", "findAll");
    }

    private boolean attemptCreate(CountDownLatch start, Catalogue catalogue) throws InterruptedException {
        start.await();
        try {
            responses.create(response(catalogue, catalogue.firstItemId(), UUID.randomUUID()));
            return true;
        } catch (DataAccessException | ConstraintViolationException expected) {
            return false;
        }
    }

    private boolean reviseAfter(CountDownLatch start, AssessmentResponse initial, short answer)
            throws InterruptedException {
        start.await();
        return responses.revise(
                initial.id(),
                initial.progressId(),
                initial.updatedAt(),
                answer,
                UUID.randomUUID(),
                Instant.parse("2026-07-18T12:10:00Z"));
    }

    private void assertInvalid(UUID progressId, UUID itemId, short answer, Instant updatedAt) {
        assertThatThrownBy(() -> new JdbcTemplate(dataSource)
                        .update(
                                """
                        INSERT INTO minduel.assessment_response
                            (id, progress_id, item_id, answer, client_command_id, answered_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?)
                        """,
                                UUID.randomUUID(),
                                progressId,
                                itemId,
                                answer,
                                UUID.randomUUID(),
                                Timestamp.from(Instant.parse("2026-07-18T12:00:00Z")),
                                updatedAt == null ? null : Timestamp.from(updatedAt)))
                .isInstanceOfAny(DataAccessException.class, ConstraintViolationException.class);
    }

    private static String explain(JdbcTemplate jdbc, String secondColumn) {
        return String.join(
                "\n",
                jdbc.queryForList(
                        "EXPLAIN SELECT * FROM minduel.assessment_response WHERE progress_id='00000000-0000-0000-0000-000000000001'::uuid AND "
                                + secondColumn + "='00000000-0000-0000-0000-000000000001'::uuid",
                        String.class));
    }

    private void completeProgress(UUID progressId) {
        new JdbcTemplate(dataSource)
                .update(
                        """
                UPDATE minduel.assessment_progress
                   SET status='COMPLETED', last_ordinal=100, completed_at=?, updated_at=?
                 WHERE id=?
                """,
                        Timestamp.from(Instant.parse("2026-07-18T12:10:00Z")),
                        Timestamp.from(Instant.parse("2026-07-18T12:10:00Z")),
                        progressId);
    }

    private Catalogue insertCatalogue() {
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
        UUID firstItemId = insertItem(jdbc, versionId, "first", 1);
        UUID secondItemId = insertItem(jdbc, versionId, "second", 2);
        UUID progressId = UUID.randomUUID();
        jdbc.update(
                """
                INSERT INTO minduel.assessment_progress
                    (id, account_id, assessment_version_id, status, last_ordinal,
                     client_revision, server_revision, started_at, updated_at)
                VALUES (?, ?, ?, 'IN_PROGRESS', 0, 0, 0, ?, ?)
                """,
                progressId,
                accountId,
                versionId,
                Timestamp.from(Instant.parse("2026-07-18T12:00:00Z")),
                Timestamp.from(Instant.parse("2026-07-18T12:00:00Z")));
        return new Catalogue(progressId, firstItemId, secondItemId);
    }

    private static UUID insertItem(JdbcTemplate jdbc, UUID versionId, String key, int ordinal) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO minduel.assessment_item
                    (id, assessment_version_id, stable_key, ordinal, reverse_key, item_quality, lifecycle)
                VALUES (?, ?, ?, ?, false, 0.75000, 'DRAFT')
                """, id, versionId, key, ordinal);
        return id;
    }

    private static AssessmentResponse response(Catalogue catalogue, UUID itemId, UUID commandId) {
        Instant answered = Instant.parse("2026-07-18T12:00:00Z");
        return new AssessmentResponse(
                UUID.randomUUID(), catalogue.progressId(), itemId, (short) 1, commandId, answered, answered);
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

    private record Catalogue(UUID progressId, UUID firstItemId, UUID secondItemId) {}
}
