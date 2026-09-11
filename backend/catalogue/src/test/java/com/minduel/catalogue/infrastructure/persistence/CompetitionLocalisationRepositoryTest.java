package com.minduel.catalogue.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minduel.catalogue.domain.CompetitionLocalisation;
import com.minduel.catalogue.domain.CompetitionLocalisationRepository;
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
@Import(CompetitionLocalisationRepositoryAdapter.class)
@Testcontainers
class CompetitionLocalisationRepositoryTest {
    private static final DockerImageName POSTGRES_18 = DockerImageName.parse(
                    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938")
            .asCompatibleSubstituteFor("postgres");

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer(POSTGRES_18)
            .withDatabaseName("minduel_competition_localisation_repository")
            .withUsername("postgres")
            .withPassword("test-only");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        CatalogueRepositoryMigrations.migrate(postgres, migrationLocations());
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("spring.flyway.locations", CompetitionLocalisationRepositoryTest::migrationLocations);
        registry.add("spring.flyway.enabled", () -> false);
    }

    @Autowired
    private CompetitionLocalisationRepositoryAdapter localisations;

    @Autowired
    private DataSource dataSource;

    @Test
    void insertsFindsAndSearchesLocalisedContent() {
        UUID versionId = insertCompetitionVersion();
        CompetitionLocalisation created = localisations.create(localisation(versionId));

        assertThat(localisations.findByVersion(versionId)).contains(created);
        assertThat(localisations.search("collaborative story", 10))
                .extracting(CompetitionLocalisation::competitionVersionId)
                .contains(versionId);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void foreignKeyLengthAndJsonShapeConstraintsAreEnforced() {
        assertInvalid(UUID.randomUUID(), "Valid", "Valid", "[]", "[]");
        UUID versionId = insertCompetitionVersion();
        assertInvalid(versionId, " ", "Valid", "[]", "[]");
        assertInvalid(versionId, "x".repeat(201), "Valid", "[]", "[]");
        assertInvalid(versionId, "Valid", " ", "[]", "[]");
        assertInvalid(versionId, "Valid", "x".repeat(5001), "[]", "[]");
        assertInvalid(versionId, "Valid", "Valid", "{}", "[]");
        assertInvalid(versionId, "Valid", "Valid", jsonArray(11, "example"), "[]");
        assertInvalid(versionId, "Valid", "Valid", "[\"" + "x".repeat(501) + "\"]", "[]");
        assertInvalid(versionId, "Valid", "Valid", "[]", jsonArray(21, "warning"));
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void duplicateAndConcurrentLocalisationForVersionAreForbidden() throws Exception {
        UUID versionId = insertCompetitionVersion();
        localisations.create(localisation(versionId));
        assertThatThrownBy(() -> localisations.create(localisation(versionId)))
                .isInstanceOfAny(
                        DataIntegrityViolationException.class,
                        org.hibernate.exception.ConstraintViolationException.class);

        UUID concurrentVersion = insertCompetitionVersion();
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> attemptCreate(start, concurrentVersion));
            var second = executor.submit(() -> attemptCreate(start, concurrentVersion));
            start.countDown();
            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
    }

    @Test
    void primarySearchUsesGinIndex() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("SET LOCAL enable_seqscan = off");
        String plan = String.join(
                "\n",
                jdbc.queryForList(
                        "EXPLAIN SELECT * FROM minduel.competition_localisation "
                                + "WHERE search_document @@ websearch_to_tsquery('simple', 'story')",
                        String.class));
        assertThat(plan).contains("idx_competition_localisation_search");
    }

    @Test
    void adapterValidatesSearchBoundsAndRepositoryExposesDomainOperationsOnly() {
        assertThatThrownBy(() -> localisations.search(" ", 10)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> localisations.search("x".repeat(101), 10))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> localisations.search("valid", 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> localisations.search("valid", 101)).isInstanceOf(IllegalArgumentException.class);
        assertThat(Arrays.stream(CompetitionLocalisationRepository.class.getMethods())
                        .map(Method::getName))
                .contains("create", "findByVersion", "search")
                .doesNotContain("update", "save", "delete", "findAll");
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

    private void assertInvalid(UUID versionId, String title, String description, String examples, String warnings) {
        assertThatThrownBy(() -> new JdbcTemplate(dataSource)
                        .update(
                                "INSERT INTO minduel.competition_localisation "
                                        + "(competition_version_id,title,description,examples,warnings) "
                                        + "VALUES (?,?,?,?::jsonb,?::jsonb)",
                                versionId,
                                title,
                                description,
                                examples,
                                warnings))
                .isInstanceOfAny(
                        DataIntegrityViolationException.class,
                        org.hibernate.exception.ConstraintViolationException.class);
    }

    private UUID insertCompetitionVersion() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        UUID author = UUID.randomUUID();
        UUID competition = UUID.randomUUID();
        UUID version = UUID.randomUUID();
        jdbc.update("INSERT INTO minduel.account (id, status) VALUES (?, 'ACTIVE')", author);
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
        return version;
    }

    private static CompetitionLocalisation localisation(UUID versionId) {
        return new CompetitionLocalisation(
                versionId,
                "Collaborative Story Exchange",
                "Build a collaborative story with your opponent.",
                List.of("Continue the opening scene"),
                List.of("Avoid excluded content"));
    }

    private static String jsonArray(int count, String value) {
        return "[\"" + String.join("\",\"", java.util.Collections.nCopies(count, value)) + "\"]";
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
