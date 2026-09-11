package com.minduel.catalogue.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minduel.catalogue.domain.CompetitionVector;
import com.minduel.catalogue.domain.CompetitionVectorRepository;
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
@Import(CompetitionVectorRepositoryAdapter.class)
@Testcontainers
class CompetitionVectorRepositoryTest {
    private static final DockerImageName POSTGRES_18 = DockerImageName.parse(
                    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938")
            .asCompatibleSubstituteFor("postgres");

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer(POSTGRES_18)
            .withDatabaseName("minduel_competition_vector_repository")
            .withUsername("postgres")
            .withPassword("test-only");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        CatalogueRepositoryMigrations.migrate(postgres, migrationLocations());
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("spring.flyway.locations", CompetitionVectorRepositoryTest::migrationLocations);
        registry.add("spring.flyway.enabled", () -> false);
    }

    @Autowired
    private CompetitionVectorRepositoryAdapter vectors;

    @Autowired
    private DataSource dataSource;

    @Test
    void insertsAndFindsExactly32Dimensions() {
        VersionGovernance governance = insertCompetitionVersion();
        CompetitionVector created = vectors.create(vector(governance.versionId()));

        assertThat(vectors.findByVersion(governance.versionId())).hasValueSatisfying(found -> {
            assertThat(found.algorithmVersion()).isEqualTo("competition-vector-v1");
            assertThat(found.values()).containsExactly(created.values());
        });
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void foreignKeyDimensionAndAlgorithmConstraintsAreEnforced() {
        assertInvalid(UUID.randomUUID(), zeroVector(32), "algorithm-v1");
        VersionGovernance governance = insertCompetitionVersion();
        assertInvalid(governance.versionId(), zeroVector(31), "algorithm-v1");
        assertInvalid(governance.versionId(), zeroVector(33), "algorithm-v1");
        assertInvalid(governance.versionId(), zeroVector(32), " ");
        assertInvalid(governance.versionId(), zeroVector(32), "x".repeat(41));
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void vectorCannotBeInsertedUpdatedOrDeletedAfterActivation() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        VersionGovernance existing = insertCompetitionVersion();
        vectors.create(vector(existing.versionId()));
        jdbc.update(
                "UPDATE minduel.competition_vector SET algorithm_version='algorithm-v2' "
                        + "WHERE competition_version_id=?",
                existing.versionId());
        activate(jdbc, existing);
        assertThatThrownBy(() -> jdbc.update(
                        "UPDATE minduel.competition_vector SET algorithm_version='algorithm-v3' "
                                + "WHERE competition_version_id=?",
                        existing.versionId()))
                .isInstanceOfAny(
                        DataIntegrityViolationException.class,
                        org.hibernate.exception.ConstraintViolationException.class);
        assertThatThrownBy(() -> jdbc.update(
                        "DELETE FROM minduel.competition_vector WHERE competition_version_id=?", existing.versionId()))
                .isInstanceOfAny(
                        DataIntegrityViolationException.class,
                        org.hibernate.exception.ConstraintViolationException.class);

        VersionGovernance activatedWithoutVector = insertCompetitionVersion();
        activate(jdbc, activatedWithoutVector);
        assertThatThrownBy(() -> vectors.create(vector(activatedWithoutVector.versionId())))
                .isInstanceOfAny(
                        DataIntegrityViolationException.class,
                        org.hibernate.exception.ConstraintViolationException.class);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void duplicateAndConcurrentVectorsForOneVersionAreForbidden() throws Exception {
        VersionGovernance existing = insertCompetitionVersion();
        vectors.create(vector(existing.versionId()));
        assertThatThrownBy(() -> vectors.create(vector(existing.versionId())))
                .isInstanceOfAny(
                        DataIntegrityViolationException.class,
                        org.hibernate.exception.ConstraintViolationException.class);

        VersionGovernance concurrent = insertCompetitionVersion();
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> attemptCreate(start, concurrent.versionId()));
            var second = executor.submit(() -> attemptCreate(start, concurrent.versionId()));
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
                        "EXPLAIN SELECT * FROM minduel.competition_vector "
                                + "WHERE competition_version_id='00000000-0000-0000-0000-000000000001'::uuid",
                        String.class));
        assertThat(plan).contains("competition_vector_pkey");
    }

    @Test
    void immutableRepositoryRequiresNoOptimisticLockAndExposesNoMutationCommand() {
        assertThat(Arrays.stream(CompetitionVectorRepository.class.getMethods()).map(Method::getName))
                .contains("create", "findByVersion")
                .doesNotContain("update", "save", "delete", "findAll");
        assertThat(CompetitionVectorEntity.class.getDeclaredFields())
                .extracting(java.lang.reflect.Field::getName)
                .doesNotContain("version");
    }

    private boolean attemptCreate(CountDownLatch start, UUID versionId) throws InterruptedException {
        start.await();
        try {
            vectors.create(vector(versionId));
            return true;
        } catch (RuntimeException expected) {
            return false;
        }
    }

    private void assertInvalid(UUID versionId, String values, String algorithmVersion) {
        assertThatThrownBy(() -> new JdbcTemplate(dataSource)
                        .update(
                                "INSERT INTO minduel.competition_vector "
                                        + "(competition_version_id, values, algorithm_version) "
                                        + "VALUES (?, CAST(? AS vector), ?)",
                                versionId,
                                values,
                                algorithmVersion))
                .isInstanceOfAny(
                        DataIntegrityViolationException.class,
                        org.hibernate.exception.ConstraintViolationException.class);
    }

    private VersionGovernance insertCompetitionVersion() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        UUID author = insertAccount(jdbc);
        UUID approver = insertAccount(jdbc);
        UUID competition = UUID.randomUUID();
        UUID version = UUID.randomUUID();
        jdbc.update(
                "INSERT INTO minduel.competition (id, stable_key, created_at) VALUES (?, ?, ?)",
                competition,
                competition.toString(),
                java.sql.Timestamp.from(Instant.parse("2026-07-18T12:00:00Z")));
        jdbc.update("""
                INSERT INTO minduel.competition_version
                    (id, competition_id, version, language, lifecycle, difficulty,
                     duration_minutes, safety_class, content_hash, author_id)
                VALUES (?, ?, 1, 'en', 'DRAFT', 'MEDIUM', 10, 'STANDARD', ?, ?)
                """, version, competition, "a".repeat(64), author);
        return new VersionGovernance(version, approver);
    }

    private static UUID insertAccount(JdbcTemplate jdbc) {
        UUID account = UUID.randomUUID();
        jdbc.update("INSERT INTO minduel.account (id, status) VALUES (?, 'ACTIVE')", account);
        return account;
    }

    private static void activate(JdbcTemplate jdbc, VersionGovernance governance) {
        jdbc.update(
                "UPDATE minduel.competition_version "
                        + "SET lifecycle='ACTIVE', approver_id=?, activated_at=? WHERE id=?",
                governance.approverId(),
                java.sql.Timestamp.from(Instant.parse("2026-07-18T13:00:00Z")),
                governance.versionId());
    }

    private static CompetitionVector vector(UUID versionId) {
        return new CompetitionVector(versionId, new float[32], "competition-vector-v1");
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

    private record VersionGovernance(UUID versionId, UUID approverId) {}
}
