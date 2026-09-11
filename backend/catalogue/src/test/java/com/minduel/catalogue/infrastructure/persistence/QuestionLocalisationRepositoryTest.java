package com.minduel.catalogue.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minduel.catalogue.domain.QuestionLocalisation;
import com.minduel.catalogue.domain.QuestionLocalisationRepository;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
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
@Import(QuestionLocalisationRepositoryAdapter.class)
@Testcontainers
class QuestionLocalisationRepositoryTest {
    private static final DockerImageName POSTGRES_18 = DockerImageName.parse(
                    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938")
            .asCompatibleSubstituteFor("postgres");

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer(POSTGRES_18)
            .withDatabaseName("minduel_question_localisation_repository")
            .withUsername("postgres")
            .withPassword("test-only");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        CatalogueRepositoryMigrations.migrate(postgres, migrationLocations());
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("spring.flyway.locations", QuestionLocalisationRepositoryTest::migrationLocations);
        registry.add("spring.flyway.enabled", () -> false);
    }

    @Autowired
    private QuestionLocalisationRepositoryAdapter localisations;

    @Autowired
    private DataSource dataSource;

    @Test
    void insertsAndFindsPlainTextLocalisation() {
        UUID versionId = insertQuestionVersion();
        QuestionLocalisation created = localisations.create(localisation(versionId));

        assertThat(localisations.findByVersion(versionId)).contains(created);
        assertThat(created.tags()).containsExactly("reflection", "conversation");
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void foreignKeyWordingHtmlAndTagShapeConstraintsAreEnforced() {
        assertInvalid(UUID.randomUUID(), "Valid wording", null, "[]");
        UUID versionId = insertQuestionVersion();
        assertInvalid(versionId, " ", null, "[]");
        assertInvalid(versionId, "<strong>Question</strong>", null, "[]");
        assertInvalid(versionId, "Question", "<em>Explanation</em>", "[]");
        assertInvalid(versionId, "Question", null, "[\"<b>tag</b>\"]");
        assertInvalid(versionId, "Question", null, "{}");
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void duplicateAndConcurrentLocalisationForVersionAreForbidden() throws Exception {
        UUID versionId = insertQuestionVersion();
        localisations.create(localisation(versionId));
        assertThatThrownBy(() -> localisations.create(localisation(versionId)))
                .isInstanceOfAny(
                        DataIntegrityViolationException.class,
                        org.hibernate.exception.ConstraintViolationException.class);

        UUID concurrentVersion = insertQuestionVersion();
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> attemptCreate(start, concurrentVersion));
            var second = executor.submit(() -> attemptCreate(start, concurrentVersion));
            start.countDown();
            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
    }

    @Test
    void primaryLookupUsesPrimaryKeyIndex() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("SET LOCAL enable_seqscan = off");
        String plan = String.join(
                "\n",
                jdbc.queryForList(
                        "EXPLAIN SELECT * FROM minduel.question_localisation "
                                + "WHERE question_version_id='00000000-0000-0000-0000-000000000001'::uuid",
                        String.class));
        assertThat(plan).contains("question_localisation_pkey");
    }

    @Test
    void immutableRepositoryNeedsNoOptimisticLockAndExposesDomainOperationsOnly() {
        assertThat(Arrays.stream(QuestionLocalisationRepository.class.getMethods())
                        .map(Method::getName))
                .contains("create", "findByVersion")
                .doesNotContain("update", "save", "delete", "findAll");
        assertThat(QuestionLocalisationEntity.class.getDeclaredFields())
                .extracting(java.lang.reflect.Field::getName)
                .doesNotContain("version");
    }

    private boolean attemptCreate(CountDownLatch start, UUID versionId) throws InterruptedException {
        start.await();
        try {
            localisations.create(localisation(versionId));
            return true;
        } catch (RuntimeException expected) {
            return false;
        }
    }

    private void assertInvalid(UUID versionId, String wording, String explanation, String tags) {
        assertThatThrownBy(() -> new JdbcTemplate(dataSource)
                        .update(
                                "INSERT INTO minduel.question_localisation "
                                        + "(question_version_id,wording,explanation,tags) "
                                        + "VALUES (?,?,?,CAST(? AS jsonb))",
                                versionId,
                                wording,
                                explanation,
                                tags))
                .isInstanceOfAny(
                        DataIntegrityViolationException.class,
                        org.hibernate.exception.ConstraintViolationException.class);
    }

    private UUID insertQuestionVersion() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        UUID author = UUID.randomUUID();
        UUID question = UUID.randomUUID();
        UUID version = UUID.randomUUID();
        jdbc.update("INSERT INTO minduel.account (id,status) VALUES (?,'ACTIVE')", author);
        jdbc.update(
                "INSERT INTO minduel.question (id,stable_key,created_at) VALUES (?,?,?)",
                question,
                question.toString(),
                java.sql.Timestamp.from(Instant.parse("2026-07-18T12:00:00Z")));
        jdbc.update("""
                INSERT INTO minduel.question_version
                    (id,question_id,version,language,lifecycle,difficulty,safety_class,
                     scoring_guidance,source_ref,licence_ref,content_hash,author_id)
                VALUES (?,?,1,'en','DRAFT','MEDIUM','STANDARD',?,?,?,?,?)
                """, version, question, "Score relevance", "curated-v1", "internal-v1", "a".repeat(64), author);
        return version;
    }

    private static QuestionLocalisation localisation(UUID versionId) {
        return new QuestionLocalisation(
                versionId,
                "What shared priority matters most to you?",
                "Discuss the reason behind your answer.",
                List.of("reflection", "conversation"));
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
