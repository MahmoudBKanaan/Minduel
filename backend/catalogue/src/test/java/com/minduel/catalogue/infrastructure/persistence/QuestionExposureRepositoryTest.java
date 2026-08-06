package com.minduel.catalogue.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minduel.catalogue.domain.QuestionExposure;
import com.minduel.catalogue.domain.QuestionExposureRepository;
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
@Import(QuestionExposureRepositoryAdapter.class)
@Testcontainers
class QuestionExposureRepositoryTest {
    private static final DockerImageName POSTGRES_18 = DockerImageName.parse(
                    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938")
            .asCompatibleSubstituteFor("postgres");

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer(POSTGRES_18)
            .withDatabaseName("minduel_question_exposure_repository")
            .withUsername("postgres")
            .withPassword("test-only");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        CatalogueRepositoryMigrations.migrate(postgres, migrationLocations());
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("spring.flyway.locations", QuestionExposureRepositoryTest::migrationLocations);
        registry.add("spring.flyway.enabled", () -> false);
    }

    @Autowired
    private QuestionExposureRepositoryAdapter exposures;

    @Autowired
    private DataSource dataSource;

    @Test
    void recordsFindsAndOrdersRecentExposureHistory() {
        OwnerVersion owner = insertOwnerVersion();
        QuestionExposure older = exposures.record(exposure(owner, UUID.randomUUID(), "12:00:00Z"));
        QuestionExposure newer = exposures.record(exposure(owner, UUID.randomUUID(), "12:01:00Z"));

        assertThat(exposures.find(owner.accountId(), older.questionVersionId(), older.battleId()))
                .contains(older);
        assertThat(exposures.findRecentByAccount(owner.accountId(), 1))
                .extracting(QuestionExposure::id)
                .containsExactly(newer.id());
        assertThatThrownBy(() -> exposures.findRecentByAccount(owner.accountId(), 0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> exposures.findRecentByAccount(owner.accountId(), 1001))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void accountAndQuestionVersionForeignKeysAreEnforced() {
        OwnerVersion owner = insertOwnerVersion();
        assertInvalid(UUID.randomUUID(), owner.questionVersionId(), UUID.randomUUID());
        assertInvalid(owner.accountId(), UUID.randomUUID(), UUID.randomUUID());
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void duplicateAndConcurrentUniqueExposurePermitsExactlyOneWinner() throws Exception {
        OwnerVersion owner = insertOwnerVersion();
        UUID battleId = UUID.randomUUID();
        exposures.record(exposure(owner, battleId, "12:00:00Z"));
        assertThatThrownBy(() -> exposures.record(exposure(owner, battleId, "12:01:00Z")))
                .isInstanceOf(DataIntegrityViolationException.class);

        OwnerVersion concurrentOwner = insertOwnerVersion();
        UUID concurrentBattle = UUID.randomUUID();
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> attemptRecord(start, concurrentOwner, concurrentBattle));
            var second = executor.submit(() -> attemptRecord(start, concurrentOwner, concurrentBattle));
            start.countDown();
            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
    }

    @Test
    void primaryQueriesUseUniqueAndAccountRecencyIndexes() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("SET LOCAL enable_seqscan = off");
        String identityPlan = explain(
                jdbc,
                "WHERE account_id='00000000-0000-0000-0000-000000000001'::uuid AND question_version_id='00000000-0000-0000-0000-000000000001'::uuid "
                        + "AND battle_id='00000000-0000-0000-0000-000000000001'::uuid");
        String recentPlan = explain(
                jdbc,
                "WHERE account_id='00000000-0000-0000-0000-000000000001'::uuid ORDER BY exposed_at DESC LIMIT 100");
        assertThat(identityPlan).contains("uq_question_exposure_account_question_battle");
        assertThat(recentPlan).contains("idx_question_exposure_account_exposed");
    }

    @Test
    void appendOnlyRepositoryNeedsNoOptimisticLockAndExposesDomainOperationsOnly() {
        assertThat(Arrays.stream(QuestionExposureRepository.class.getMethods()).map(Method::getName))
                .contains("record", "find", "findRecentByAccount")
                .doesNotContain("update", "save", "delete", "findAll");
        assertThat(QuestionExposureEntity.class.getDeclaredFields())
                .extracting(java.lang.reflect.Field::getName)
                .doesNotContain("version");
    }

    private boolean attemptRecord(CountDownLatch start, OwnerVersion owner, UUID battleId) throws InterruptedException {
        start.await();
        try {
            exposures.record(exposure(owner, battleId, "12:00:00Z"));
            return true;
        } catch (DataIntegrityViolationException expected) {
            return false;
        }
    }

    private void assertInvalid(UUID accountId, UUID questionVersionId, UUID battleId) {
        assertThatThrownBy(() -> new JdbcTemplate(dataSource)
                        .update(
                                "INSERT INTO minduel.question_exposure "
                                        + "(id,account_id,question_version_id,battle_id,exposed_at) VALUES (?,?,?,?,?)",
                                UUID.randomUUID(),
                                accountId,
                                questionVersionId,
                                battleId,
                                java.sql.Timestamp.from(Instant.parse("2026-07-18T12:00:00Z"))))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private OwnerVersion insertOwnerVersion() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        UUID account = UUID.randomUUID();
        UUID question = UUID.randomUUID();
        UUID version = UUID.randomUUID();
        jdbc.update("INSERT INTO minduel.account (id,status) VALUES (?,'ACTIVE')", account);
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
                """, version, question, "Score relevance", "curated-v1", "internal-v1", "a".repeat(64), account);
        return new OwnerVersion(account, version);
    }

    private static QuestionExposure exposure(OwnerVersion owner, UUID battleId, String time) {
        return new QuestionExposure(
                UUID.randomUUID(),
                owner.accountId(),
                owner.questionVersionId(),
                battleId,
                Instant.parse("2026-07-18T" + time));
    }

    private static String explain(JdbcTemplate jdbc, String predicate) {
        return String.join(
                "\n", jdbc.queryForList("EXPLAIN SELECT * FROM minduel.question_exposure " + predicate, String.class));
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

    private record OwnerVersion(UUID accountId, UUID questionVersionId) {}
}
