package com.minduel.catalogue.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minduel.catalogue.domain.CompetitionVersion;
import com.minduel.catalogue.domain.CompetitionVersionRepository;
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
@Import(CompetitionVersionRepositoryAdapter.class)
@Testcontainers
class CompetitionVersionRepositoryTest {
    private static final DockerImageName POSTGRES_18 = DockerImageName.parse(
                    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938")
            .asCompatibleSubstituteFor("postgres");

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer(POSTGRES_18)
            .withDatabaseName("minduel_competition_version_repository")
            .withUsername("postgres")
            .withPassword("test-only");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        CatalogueRepositoryMigrations.migrate(postgres, migrationLocations());
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("spring.flyway.locations", CompetitionVersionRepositoryTest::migrationLocations);
        registry.add("spring.flyway.enabled", () -> false);
    }

    @Autowired
    private CompetitionVersionRepositoryAdapter versions;

    @Autowired
    private DataSource dataSource;

    @Test
    void insertsFindsActivatesAndListsVersionByLanguage() {
        Governance governance = insertGovernance();
        CompetitionVersion draft = versions.create(draft(governance, UUID.randomUUID(), "en"));
        Instant activatedAt = Instant.parse("2026-07-18T13:00:00Z");

        assertThat(versions.findIdentity(governance.competitionId(), 1, "en")).contains(draft);
        assertThat(versions.activate(draft.id(), "DRAFT", governance.approverId(), activatedAt))
                .isTrue();
        assertThat(versions.findActiveByLanguage("en"))
                .extracting(CompetitionVersion::id)
                .contains(draft.id());
        assertThat(versions.findActiveByLanguage("ar"))
                .extracting(CompetitionVersion::id)
                .doesNotContain(draft.id());
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void foreignKeyVersionLanguageLifecycleContentAndApprovalConstraintsAreEnforced() {
        Governance governance = insertGovernance();
        assertInvalid(
                UUID.randomUUID(),
                1,
                "en",
                "DRAFT",
                "MEDIUM",
                10,
                "STANDARD",
                "a".repeat(64),
                governance.authorId(),
                null,
                null);
        assertInvalid(
                governance.competitionId(),
                0,
                "en",
                "DRAFT",
                "MEDIUM",
                10,
                "STANDARD",
                "a".repeat(64),
                governance.authorId(),
                null,
                null);
        assertInvalid(
                governance.competitionId(),
                1,
                "fr",
                "DRAFT",
                "MEDIUM",
                10,
                "STANDARD",
                "a".repeat(64),
                governance.authorId(),
                null,
                null);
        assertInvalid(
                governance.competitionId(),
                1,
                "en",
                "UNKNOWN",
                "MEDIUM",
                10,
                "STANDARD",
                "a".repeat(64),
                governance.authorId(),
                null,
                null);
        assertInvalid(
                governance.competitionId(),
                1,
                "en",
                "DRAFT",
                " ",
                10,
                "STANDARD",
                "a".repeat(64),
                governance.authorId(),
                null,
                null);
        assertInvalid(
                governance.competitionId(),
                1,
                "en",
                "DRAFT",
                "MEDIUM",
                0,
                "STANDARD",
                "a".repeat(64),
                governance.authorId(),
                null,
                null);
        assertInvalid(
                governance.competitionId(),
                1,
                "en",
                "DRAFT",
                "MEDIUM",
                10,
                " ",
                "a".repeat(64),
                governance.authorId(),
                null,
                null);
        assertInvalid(
                governance.competitionId(),
                1,
                "en",
                "DRAFT",
                "MEDIUM",
                10,
                "STANDARD",
                "invalid",
                governance.authorId(),
                null,
                null);
        assertInvalid(
                governance.competitionId(),
                1,
                "en",
                "DRAFT",
                "MEDIUM",
                10,
                "STANDARD",
                "a".repeat(64),
                governance.authorId(),
                governance.authorId(),
                null);
        assertInvalid(
                governance.competitionId(),
                1,
                "en",
                "ACTIVE",
                "MEDIUM",
                10,
                "STANDARD",
                "a".repeat(64),
                governance.authorId(),
                null,
                null);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void duplicateCompetitionVersionLanguageIsForbidden() {
        Governance governance = insertGovernance();
        versions.create(draft(governance, UUID.randomUUID(), "en"));
        assertThatThrownBy(() -> versions.create(draft(governance, UUID.randomUUID(), "en")))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThat(versions.create(draft(governance, UUID.randomUUID(), "ar"))).isNotNull();
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentDuplicateIdentityPermitsExactlyOneWinner() throws Exception {
        Governance governance = insertGovernance();
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> attemptCreate(start, governance));
            var second = executor.submit(() -> attemptCreate(start, governance));
            start.countDown();
            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void expectedLifecycleActivationPermitsExactlyOneWinnerAndRejectsSelfApproval() throws Exception {
        Governance governance = insertGovernance();
        CompetitionVersion draft = versions.create(draft(governance, UUID.randomUUID(), "en"));
        assertThat(versions.activate(draft.id(), "DRAFT", governance.authorId(), Instant.parse("2026-07-18T13:00:00Z")))
                .isFalse();
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> activateAfter(start, draft, governance.approverId()));
            var second = executor.submit(() -> activateAfter(start, draft, governance.approverId()));
            start.countDown();
            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
    }

    @Test
    void primaryQueriesUseIdentityAndLifecycleLanguageIndexes() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("SET LOCAL enable_seqscan = off");
        String identityPlan = String.join(
                "\n",
                jdbc.queryForList(
                        "EXPLAIN SELECT * FROM minduel.competition_version "
                                + "WHERE competition_id='00000000-0000-0000-0000-000000000001'::uuid AND version=1 AND language='en'",
                        String.class));
        String activePlan = String.join(
                "\n",
                jdbc.queryForList(
                        "EXPLAIN SELECT * FROM minduel.competition_version "
                                + "WHERE lifecycle='ACTIVE' AND language='en' ORDER BY activated_at DESC",
                        String.class));
        assertThat(identityPlan).contains("uq_competition_version_identity");
        assertThat(activePlan).contains("idx_competition_version_lifecycle_language");
    }

    @Test
    void repositoryExposesExpectedLifecycleCommandsInsteadOfGenericUpdates() {
        assertThat(Arrays.stream(CompetitionVersionRepository.class.getMethods())
                        .map(Method::getName))
                .contains("create", "findIdentity", "findActiveByLanguage", "activate")
                .doesNotContain("update", "save", "delete", "findAll");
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

    private boolean activateAfter(CountDownLatch start, CompetitionVersion draft, UUID approver)
            throws InterruptedException {
        start.await();
        return versions.activate(draft.id(), "DRAFT", approver, Instant.parse("2026-07-18T13:00:00Z"));
    }

    private void assertInvalid(
            UUID competitionId,
            int version,
            String language,
            String lifecycle,
            String difficulty,
            int duration,
            String safetyClass,
            String hash,
            UUID author,
            UUID approver,
            Instant activatedAt) {
        assertThatThrownBy(() -> new JdbcTemplate(dataSource)
                        .update(
                                """
                        INSERT INTO minduel.competition_version
                            (id, competition_id, version, language, lifecycle, difficulty,
                             duration_minutes, safety_class, content_hash, author_id, approver_id, activated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                                UUID.randomUUID(),
                                competitionId,
                                version,
                                language,
                                lifecycle,
                                difficulty,
                                duration,
                                safetyClass,
                                hash,
                                author,
                                approver,
                                activatedAt))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private Governance insertGovernance() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        UUID author = insertAccount(jdbc);
        UUID approver = insertAccount(jdbc);
        UUID competition = UUID.randomUUID();
        jdbc.update(
                "INSERT INTO minduel.competition (id, stable_key, created_at) VALUES (?, ?, ?)",
                competition,
                competition.toString(),
                java.sql.Timestamp.from(Instant.parse("2026-07-18T12:00:00Z")));
        return new Governance(competition, author, approver);
    }

    private static UUID insertAccount(JdbcTemplate jdbc) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO minduel.account (id, status) VALUES (?, 'ACTIVE')", id);
        return id;
    }

    private static CompetitionVersion draft(Governance governance, UUID id, String language) {
        return CompetitionVersion.identity(
                id,
                governance.competitionId(),
                1,
                language,
                "DRAFT",
                "MEDIUM",
                10,
                "STANDARD",
                "a".repeat(64),
                governance.authorId(),
                null,
                null);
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

    private record Governance(UUID competitionId, UUID authorId, UUID approverId) {}
}
