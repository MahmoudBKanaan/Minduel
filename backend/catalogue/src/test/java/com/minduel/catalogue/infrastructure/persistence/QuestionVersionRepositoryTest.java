package com.minduel.catalogue.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minduel.catalogue.domain.QuestionVersion;
import com.minduel.catalogue.domain.QuestionVersionRepository;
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
@ContextConfiguration(classes = CompetitionRepositoryTest.PersistenceTestConfiguration.class)
@Import(QuestionVersionRepositoryAdapter.class)
@Testcontainers
class QuestionVersionRepositoryTest {
    private static final DockerImageName POSTGRES_18 = DockerImageName.parse(
                    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938")
            .asCompatibleSubstituteFor("postgres");

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer(POSTGRES_18)
            .withDatabaseName("minduel_question_version_repository")
            .withUsername("postgres")
            .withPassword("test-only");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        CatalogueRepositoryMigrations.migrate(postgres, migrationLocations());
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("spring.flyway.locations", QuestionVersionRepositoryTest::migrationLocations);
        registry.add("spring.flyway.enabled", () -> false);
    }

    @Autowired
    private QuestionVersionRepositoryAdapter versions;

    @Autowired
    private DataSource dataSource;

    @Test
    void insertsFindsActivatesAndListsByLanguage() {
        Governance governance = insertGovernance();
        QuestionVersion draft = versions.create(draft(governance, UUID.randomUUID(), "en"));
        Instant activatedAt = Instant.parse("2026-07-18T13:00:00Z");

        assertThat(versions.findIdentity(governance.questionId(), 1, "en")).contains(draft);
        assertThat(versions.activate(draft.id(), "DRAFT", governance.approverId(), activatedAt))
                .isTrue();
        assertThat(versions.findActiveByLanguage("en"))
                .extracting(QuestionVersion::id)
                .contains(draft.id());
        assertThat(versions.findActiveByLanguage("ar"))
                .extracting(QuestionVersion::id)
                .doesNotContain(draft.id());
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void foreignKeyIdentityLanguageLifecycleContentAndApprovalConstraintsAreEnforced() {
        Governance governance = insertGovernance();
        assertInvalid(
                UUID.randomUUID(),
                1,
                "en",
                "DRAFT",
                "MEDIUM",
                "STANDARD",
                "Guidance",
                "source",
                "licence",
                "a".repeat(64),
                governance.authorId(),
                null,
                null);
        assertInvalid(
                governance.questionId(),
                0,
                "en",
                "DRAFT",
                "MEDIUM",
                "STANDARD",
                "Guidance",
                "source",
                "licence",
                "a".repeat(64),
                governance.authorId(),
                null,
                null);
        assertInvalid(
                governance.questionId(),
                1,
                "fr",
                "DRAFT",
                "MEDIUM",
                "STANDARD",
                "Guidance",
                "source",
                "licence",
                "a".repeat(64),
                governance.authorId(),
                null,
                null);
        assertInvalid(
                governance.questionId(),
                1,
                "en",
                "UNKNOWN",
                "MEDIUM",
                "STANDARD",
                "Guidance",
                "source",
                "licence",
                "a".repeat(64),
                governance.authorId(),
                null,
                null);
        assertInvalid(
                governance.questionId(),
                1,
                "en",
                "DRAFT",
                " ",
                "STANDARD",
                "Guidance",
                "source",
                "licence",
                "a".repeat(64),
                governance.authorId(),
                null,
                null);
        assertInvalid(
                governance.questionId(),
                1,
                "en",
                "DRAFT",
                "MEDIUM",
                "STANDARD",
                " ",
                "source",
                "licence",
                "a".repeat(64),
                governance.authorId(),
                null,
                null);
        assertInvalid(
                governance.questionId(),
                1,
                "en",
                "DRAFT",
                "MEDIUM",
                "STANDARD",
                "Guidance",
                "source",
                "licence",
                "invalid",
                governance.authorId(),
                null,
                null);
        assertInvalid(
                governance.questionId(),
                1,
                "en",
                "DRAFT",
                "MEDIUM",
                "STANDARD",
                "Guidance",
                "source",
                "licence",
                "a".repeat(64),
                governance.authorId(),
                governance.authorId(),
                null);
        assertInvalid(
                governance.questionId(),
                1,
                "en",
                "ACTIVE",
                "MEDIUM",
                "STANDARD",
                "Guidance",
                "source",
                "licence",
                "a".repeat(64),
                governance.authorId(),
                null,
                null);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void duplicateAndConcurrentIdentityPermitsExactlyOneWinner() throws Exception {
        Governance governance = insertGovernance();
        versions.create(draft(governance, UUID.randomUUID(), "en"));
        assertThatThrownBy(() -> versions.create(draft(governance, UUID.randomUUID(), "en")))
                .isInstanceOf(DataIntegrityViolationException.class);

        Governance concurrent = insertGovernance();
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> attemptCreate(start, concurrent));
            var second = executor.submit(() -> attemptCreate(start, concurrent));
            start.countDown();
            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void expectedLifecycleActivationProvidesOptimisticConcurrencyWithoutVersionColumn() throws Exception {
        Governance governance = insertGovernance();
        QuestionVersion draft = versions.create(draft(governance, UUID.randomUUID(), "en"));
        assertThat(versions.activate(draft.id(), "DRAFT", governance.authorId(), Instant.parse("2026-07-18T13:00:00Z")))
                .isFalse();
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> activateAfter(start, draft, governance.approverId()));
            var second = executor.submit(() -> activateAfter(start, draft, governance.approverId()));
            start.countDown();
            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
        assertThat(QuestionVersionEntity.class.getDeclaredFields())
                .extracting(java.lang.reflect.Field::getName)
                .doesNotContain("optimisticLockVersion");
    }

    @Test
    void primaryQueriesUseIdentityAndLifecycleLanguageIndexes() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("SET LOCAL enable_seqscan = off");
        String identityPlan = explain(
                jdbc, "WHERE question_id='00000000-0000-0000-0000-000000000001'::uuid AND version=1 AND language='en'");
        String activePlan = explain(jdbc, "WHERE lifecycle='ACTIVE' AND language='en' ORDER BY activated_at DESC");
        assertThat(identityPlan).contains("uq_question_version_identity");
        assertThat(activePlan).contains("idx_question_version_lifecycle_language");
    }

    @Test
    void repositoryExposesGovernedCommandsOnly() {
        assertThat(Arrays.stream(QuestionVersionRepository.class.getMethods()).map(Method::getName))
                .contains("create", "findIdentity", "findActiveByLanguage", "activate")
                .doesNotContain("update", "save", "delete", "findAll");
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void localisationRejectsBlankWordingHtmlAndNonArrayTags() {
        Governance governance = insertGovernance();
        QuestionVersion version = versions.create(draft(governance, UUID.randomUUID(), "en"));
        assertInvalidLocalisation(version.id(), " ", null, "[]");
        assertInvalidLocalisation(version.id(), "<strong>Prompt</strong>", null, "[]");
        assertInvalidLocalisation(version.id(), "Plain prompt", "<em>Explanation</em>", "[]");
        assertInvalidLocalisation(version.id(), "Plain prompt", null, "[\"<b>tag</b>\"]");
        assertInvalidLocalisation(version.id(), "Plain prompt", null, "{}");
    }

    private boolean attemptCreate(CountDownLatch start, Governance governance) throws InterruptedException {
        start.await();
        try {
            versions.create(draft(governance, UUID.randomUUID(), "en"));
            return true;
        } catch (DataIntegrityViolationException expected) {
            return false;
        }
    }

    private boolean activateAfter(CountDownLatch start, QuestionVersion draft, UUID approver)
            throws InterruptedException {
        start.await();
        return versions.activate(draft.id(), "DRAFT", approver, Instant.parse("2026-07-18T13:00:00Z"));
    }

    private void assertInvalid(
            UUID questionId,
            int version,
            String language,
            String lifecycle,
            String difficulty,
            String safetyClass,
            String guidance,
            String source,
            String licence,
            String hash,
            UUID author,
            UUID approver,
            Instant activatedAt) {
        assertThatThrownBy(() -> new JdbcTemplate(dataSource)
                        .update(
                                """
                        INSERT INTO minduel.question_version
                            (id, question_id, version, language, lifecycle, difficulty, safety_class,
                             scoring_guidance, source_ref, licence_ref, content_hash,
                             author_id, approver_id, activated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                                UUID.randomUUID(),
                                questionId,
                                version,
                                language,
                                lifecycle,
                                difficulty,
                                safetyClass,
                                guidance,
                                source,
                                licence,
                                hash,
                                author,
                                approver,
                                activatedAt))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private void assertInvalidLocalisation(UUID questionVersionId, String wording, String explanation, String tags) {
        assertThatThrownBy(() -> new JdbcTemplate(dataSource)
                        .update(
                                "INSERT INTO minduel.question_localisation "
                                        + "(question_version_id, wording, explanation, tags) "
                                        + "VALUES (?, ?, ?, CAST(? AS jsonb))",
                                questionVersionId,
                                wording,
                                explanation,
                                tags))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private Governance insertGovernance() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        UUID author = insertAccount(jdbc);
        UUID approver = insertAccount(jdbc);
        UUID question = UUID.randomUUID();
        jdbc.update(
                "INSERT INTO minduel.question (id, stable_key, created_at) VALUES (?, ?, ?)",
                question,
                question.toString(),
                java.sql.Timestamp.from(Instant.parse("2026-07-18T12:00:00Z")));
        return new Governance(question, author, approver);
    }

    private static UUID insertAccount(JdbcTemplate jdbc) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO minduel.account (id, status) VALUES (?, 'ACTIVE')", id);
        return id;
    }

    private static QuestionVersion draft(Governance governance, UUID id, String language) {
        return QuestionVersion.identity(
                id,
                governance.questionId(),
                1,
                language,
                "DRAFT",
                "MEDIUM",
                "STANDARD",
                "Score the relevance and clarity of the peer answer.",
                "curated-v1",
                "internal-v1",
                "a".repeat(64),
                governance.authorId(),
                null,
                null);
    }

    private static String explain(JdbcTemplate jdbc, String predicate) {
        return String.join(
                "\n", jdbc.queryForList("EXPLAIN SELECT * FROM minduel.question_version " + predicate, String.class));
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

    private record Governance(UUID questionId, UUID authorId, UUID approverId) {}
}
