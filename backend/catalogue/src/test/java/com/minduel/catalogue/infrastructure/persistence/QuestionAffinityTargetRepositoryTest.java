package com.minduel.catalogue.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minduel.catalogue.domain.QuestionAffinityTarget;
import com.minduel.catalogue.domain.QuestionAffinityTargetRepository;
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
@Import(QuestionAffinityTargetRepositoryAdapter.class)
@Testcontainers
class QuestionAffinityTargetRepositoryTest {
    private static final DockerImageName POSTGRES_18 = DockerImageName.parse(
                    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938")
            .asCompatibleSubstituteFor("postgres");

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer(POSTGRES_18)
            .withDatabaseName("minduel_question_affinity_target_repository")
            .withUsername("postgres")
            .withPassword("test-only");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        CatalogueRepositoryMigrations.migrate(postgres, migrationLocations());
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("spring.flyway.locations", QuestionAffinityTargetRepositoryTest::migrationLocations);
        registry.add("spring.flyway.enabled", () -> false);
    }

    @Autowired
    private QuestionAffinityTargetRepositoryAdapter targets;

    @Autowired
    private DataSource dataSource;

    @Test
    void insertsAndFindsVectorAndNeutralTargets() {
        UUID vectorVersion = insertQuestionVersion();
        UUID neutralVersion = insertQuestionVersion();
        QuestionAffinityTarget vector = targets.create(vectorTarget(vectorVersion));
        QuestionAffinityTarget neutral = targets.create(neutralTarget(neutralVersion));

        assertThat(targets.findByVersion(vectorVersion)).hasValueSatisfying(found -> {
            assertThat(found.neutral()).isFalse();
            assertThat(found.values()).containsExactly(vector.values());
        });
        assertThat(targets.findByVersion(neutralVersion)).contains(neutral);
        assertThat(neutral.values()).isNull();
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void foreignKeyVectorNeutralAndAlgorithmConstraintsAreEnforced() {
        assertInvalid(UUID.randomUUID(), null, true, "target-v1");
        UUID versionId = insertQuestionVersion();
        assertInvalid(versionId, zeroVector(32), true, "target-v1");
        assertInvalid(versionId, null, false, "target-v1");
        assertInvalid(versionId, zeroVector(31), false, "target-v1");
        assertInvalid(versionId, zeroVector(33), false, "target-v1");
        assertInvalid(versionId, zeroVector(32), false, " ");
        assertInvalid(versionId, zeroVector(32), false, "x".repeat(41));
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void duplicateAndConcurrentTargetsForVersionAreForbidden() throws Exception {
        UUID versionId = insertQuestionVersion();
        targets.create(vectorTarget(versionId));
        assertThatThrownBy(() -> targets.create(vectorTarget(versionId)))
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
                        "EXPLAIN SELECT * FROM minduel.question_affinity_target "
                                + "WHERE question_version_id='00000000-0000-0000-0000-000000000001'::uuid",
                        String.class));
        assertThat(plan).contains("question_affinity_target_pkey");
    }

    @Test
    void immutableRepositoryNeedsNoOptimisticLockAndExposesDomainOperationsOnly() {
        assertThat(Arrays.stream(QuestionAffinityTargetRepository.class.getMethods())
                        .map(Method::getName))
                .contains("create", "findByVersion")
                .doesNotContain("update", "save", "delete", "findAll");
        assertThat(QuestionAffinityTargetEntity.class.getDeclaredFields())
                .extracting(java.lang.reflect.Field::getName)
                .doesNotContain("version");
    }

    private boolean attemptCreate(CountDownLatch start, UUID versionId) throws InterruptedException {
        start.await();
        try {
            targets.create(vectorTarget(versionId));
            return true;
        } catch (RuntimeException expected) {
            return false;
        }
    }

    private void assertInvalid(UUID versionId, String values, boolean neutral, String algorithmVersion) {
        assertThatThrownBy(() -> new JdbcTemplate(dataSource)
                        .update(
                                "INSERT INTO minduel.question_affinity_target "
                                        + "(question_version_id,values,neutral,algorithm_version) "
                                        + "VALUES (?,CAST(? AS vector),?,?)",
                                versionId,
                                values,
                                neutral,
                                algorithmVersion))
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

    private static QuestionAffinityTarget vectorTarget(UUID versionId) {
        return new QuestionAffinityTarget(versionId, new float[32], false, "target-v1");
    }

    private static QuestionAffinityTarget neutralTarget(UUID versionId) {
        return new QuestionAffinityTarget(versionId, null, true, "target-v1");
    }

    private static String zeroVector(int dimensions) {
        return "[" + String.join(",", java.util.Collections.nCopies(dimensions, "0")) + "]";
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
