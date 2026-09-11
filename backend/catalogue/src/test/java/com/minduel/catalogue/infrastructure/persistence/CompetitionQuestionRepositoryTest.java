package com.minduel.catalogue.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minduel.catalogue.domain.CompetitionQuestion;
import com.minduel.catalogue.domain.CompetitionQuestionRepository;
import java.lang.reflect.Method;
import java.math.BigDecimal;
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
@Import(CompetitionQuestionRepositoryAdapter.class)
@Testcontainers
class CompetitionQuestionRepositoryTest {
    private static final DockerImageName POSTGRES_18 = DockerImageName.parse(
                    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938")
            .asCompatibleSubstituteFor("postgres");

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer(POSTGRES_18)
            .withDatabaseName("minduel_competition_question_repository")
            .withUsername("postgres")
            .withPassword("test-only");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        CatalogueRepositoryMigrations.migrate(postgres, migrationLocations());
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("spring.flyway.locations", CompetitionQuestionRepositoryTest::migrationLocations);
        registry.add("spring.flyway.enabled", () -> false);
    }

    @Autowired
    private CompetitionQuestionRepositoryAdapter associations;

    @Autowired
    private DataSource dataSource;

    @Test
    void insertsFindsAndQueriesAssociationInBothDirections() {
        VersionPair pair = insertVersionPair();
        CompetitionQuestion created = associations.create(association(pair, "0.75000"));

        assertThat(associations.find(pair.competitionVersionId(), pair.questionVersionId()))
                .contains(created);
        assertThat(associations.findByCompetitionVersion(pair.competitionVersionId()))
                .containsExactly(created);
        assertThat(associations.findByQuestionVersion(pair.questionVersionId())).containsExactly(created);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void foreignKeysAndInclusiveWeightBoundsAreEnforced() {
        VersionPair pair = insertVersionPair();
        assertThat(associations.create(association(pair, "0.00000"))).isNotNull();
        VersionPair upper = insertVersionPair();
        assertThat(associations.create(association(upper, "1.00000"))).isNotNull();
        assertInvalid(UUID.randomUUID(), pair.questionVersionId(), "0.50000");
        assertInvalid(pair.competitionVersionId(), UUID.randomUUID(), "0.50000");
        VersionPair below = insertVersionPair();
        assertInvalid(below.competitionVersionId(), below.questionVersionId(), "-0.00001");
        VersionPair above = insertVersionPair();
        assertInvalid(above.competitionVersionId(), above.questionVersionId(), "1.00001");
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void duplicateAndConcurrentAssociationPermitsExactlyOneWinner() throws Exception {
        VersionPair pair = insertVersionPair();
        associations.create(association(pair, "0.50000"));
        assertThatThrownBy(() -> associations.create(association(pair, "0.50000")))
                .isInstanceOfAny(
                        DataIntegrityViolationException.class,
                        org.hibernate.exception.ConstraintViolationException.class);

        VersionPair concurrent = insertVersionPair();
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> attemptCreate(start, concurrent));
            var second = executor.submit(() -> attemptCreate(start, concurrent));
            start.countDown();
            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
    }

    @Test
    void primaryQueriesUseCompositeAndReverseIndexes() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("SET LOCAL enable_seqscan = off");
        String competitionPlan = explain(
                jdbc,
                "WHERE competition_version_id='00000000-0000-0000-0000-000000000001'::uuid ORDER BY question_version_id");
        String questionPlan = explain(
                jdbc,
                "WHERE question_version_id='00000000-0000-0000-0000-000000000001'::uuid ORDER BY competition_version_id");
        assertThat(competitionPlan).contains("competition_question_pkey");
        assertThat(questionPlan).contains("idx_competition_question_question_version");
    }

    @Test
    void immutableRepositoryNeedsNoOptimisticLockAndExposesDomainOperationsOnly() {
        assertThat(Arrays.stream(CompetitionQuestionRepository.class.getMethods())
                        .map(Method::getName))
                .contains("create", "find", "findByCompetitionVersion", "findByQuestionVersion")
                .doesNotContain("update", "save", "delete", "findAll");
        assertThat(CompetitionQuestionEntity.class.getDeclaredFields())
                .extracting(java.lang.reflect.Field::getName)
                .doesNotContain("version");
    }

    private boolean attemptCreate(CountDownLatch start, VersionPair pair) throws InterruptedException {
        start.await();
        try {
            associations.create(association(pair, "0.50000"));
            return true;
        } catch (RuntimeException expected) {
            return false;
        }
    }

    private void assertInvalid(UUID competitionVersionId, UUID questionVersionId, String weight) {
        assertThatThrownBy(() -> new JdbcTemplate(dataSource)
                        .update(
                                "INSERT INTO minduel.competition_question "
                                        + "(competition_version_id,question_version_id,weight) VALUES (?,?,?)",
                                competitionVersionId,
                                questionVersionId,
                                new BigDecimal(weight)))
                .isInstanceOfAny(
                        DataIntegrityViolationException.class,
                        org.hibernate.exception.ConstraintViolationException.class);
    }

    private VersionPair insertVersionPair() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        UUID author = UUID.randomUUID();
        UUID competition = UUID.randomUUID();
        UUID competitionVersion = UUID.randomUUID();
        UUID question = UUID.randomUUID();
        UUID questionVersion = UUID.randomUUID();
        jdbc.update("INSERT INTO minduel.account (id,status) VALUES (?,'ACTIVE')", author);
        jdbc.update(
                "INSERT INTO minduel.competition (id,stable_key,created_at) VALUES (?,?,?)",
                competition,
                competition.toString(),
                java.sql.Timestamp.from(Instant.parse("2026-07-18T12:00:00Z")));
        jdbc.update("""
                INSERT INTO minduel.competition_version
                    (id,competition_id,version,language,lifecycle,difficulty,duration_minutes,
                     safety_class,content_hash,author_id)
                VALUES (?,?,1,'en','DRAFT','MEDIUM',10,'STANDARD',?,?)
                """, competitionVersion, competition, "a".repeat(64), author);
        jdbc.update(
                "INSERT INTO minduel.question (id,stable_key,created_at) VALUES (?,?,?)",
                question,
                question.toString(),
                java.sql.Timestamp.from(Instant.parse("2026-07-18T12:00:00Z")));
        jdbc.update(
                """
                INSERT INTO minduel.question_version
                    (id,question_id,version,language,lifecycle,difficulty,safety_class,
                     scoring_guidance,source_ref,licence_ref,content_hash,author_id)
                VALUES (?,?,1,'en','DRAFT','MEDIUM','STANDARD',?,?,?,?,?)
                """, questionVersion, question, "Score relevance", "curated-v1", "internal-v1", "b".repeat(64), author);
        return new VersionPair(competitionVersion, questionVersion);
    }

    private static CompetitionQuestion association(VersionPair pair, String weight) {
        return new CompetitionQuestion(pair.competitionVersionId(), pair.questionVersionId(), new BigDecimal(weight));
    }

    private static String explain(JdbcTemplate jdbc, String predicate) {
        return String.join(
                "\n",
                jdbc.queryForList("EXPLAIN SELECT * FROM minduel.competition_question " + predicate, String.class));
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

    private record VersionPair(UUID competitionVersionId, UUID questionVersionId) {}
}
