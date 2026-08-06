package com.minduel.progression.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minduel.progression.domain.ParticipantProgression;
import com.minduel.progression.domain.ParticipantProgressionRepository;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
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
@ContextConfiguration(classes = ParticipantProgressionRepositoryTest.PersistenceTestConfiguration.class)
@Import(ParticipantProgressionRepositoryAdapter.class)
@Testcontainers
class ParticipantProgressionRepositoryTest {
    private static final DockerImageName POSTGRES_18 = DockerImageName.parse(
                    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938")
            .asCompatibleSubstituteFor("postgres");

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer(POSTGRES_18)
            .withDatabaseName("minduel_participant_progression_repository")
            .withUsername("postgres")
            .withPassword("test-only");

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        ProgressionRepositoryMigrations.migrate(postgres);
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("spring.flyway.locations", ParticipantProgressionRepositoryTest::migrationLocations);
        registry.add("spring.flyway.enabled", () -> "false");
    }

    @Autowired
    private ParticipantProgressionRepositoryAdapter progressions;

    @Autowired
    private DataSource dataSource;

    @BeforeEach
    void cleanProgressionTables() {
        new JdbcTemplate(dataSource)
                .execute("TRUNCATE minduel.progression_integrity_action, minduel.experience_award, "
                        + "minduel.participant_progression CASCADE");
    }

    @Test
    void createsAndQueriesDomainProgression() {
        UUID accountId = insertAccount();
        ParticipantProgression progression = progression(accountId, "10.00", (short) 1);
        progressions.create(progression);
        assertThat(progressions.findByAccountId(accountId)).contains(progression);
        assertThat(progressions.findByTitle((short) 1)).containsExactly(progression);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void foreignKeyExperienceTitleAndVersionConstraintsAreEnforced() {
        assertInvalid(UUID.randomUUID(), "10.00", 1, 0);
        UUID accountId = insertAccount();
        assertInvalid(accountId, "-0.01", 1, 0);
        assertInvalid(accountId, "1000.01", 1, 0);
        assertInvalid(accountId, "10.00", -1, 0);
        assertInvalid(accountId, "10.00", 10, 0);
        assertInvalid(accountId, "10.00", 1, -1);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void duplicateProgressionForAccountIsForbidden() {
        UUID accountId = insertAccount();
        progressions.create(progression(accountId, "0.00", (short) 0));
        assertThatThrownBy(() -> progressions.create(progression(accountId, "1.00", (short) 0)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void optimisticUpdateAllowsOneConcurrentWriterAndRejectsStaleOrInvalidAwards() throws Exception {
        UUID accountId = insertAccount();
        progressions.create(progression(accountId, "10.00", (short) 1));
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> applyAfter(start, accountId));
            var second = executor.submit(() -> applyAfter(start, accountId));
            start.countDown();
            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
        assertThat(progressions.applyExperience(accountId, 0, new BigDecimal("0.50"), (short) 1))
                .isFalse();
        assertThat(progressions.applyExperience(accountId, 1, new BigDecimal("1.01"), (short) 1))
                .isFalse();
        assertThat(progressions.applyExperience(accountId, 1, new BigDecimal("0.50"), (short) 10))
                .isFalse();
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void updateTriggerAndPrimaryQueryIndexAreEffective() throws Exception {
        UUID accountId = insertAccount();
        progressions.create(progression(accountId, "10.00", (short) 1));
        Instant before = new JdbcTemplate(dataSource)
                .queryForObject(
                        "SELECT updated_at FROM minduel.participant_progression WHERE account_id=?",
                        Instant.class,
                        accountId);
        assertThat(progressions.applyExperience(accountId, 0, new BigDecimal("0.50"), (short) 1))
                .isTrue();
        Instant after = new JdbcTemplate(dataSource)
                .queryForObject(
                        "SELECT updated_at FROM minduel.participant_progression WHERE account_id=?",
                        Instant.class,
                        accountId);
        assertThat(after).isAfterOrEqualTo(before);

        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("SET enable_seqscan = off");
        assertThat(String.join(
                        "\n",
                        jdbc.queryForList(
                                "EXPLAIN SELECT * FROM minduel.participant_progression "
                                        + "WHERE title_index=1 ORDER BY total_experience DESC",
                                String.class)))
                .contains("idx_participant_progression_title_experience");
    }

    @Test
    void repositoryBoundaryExposesOnlyDomainOperations() {
        assertThat(ParticipantProgressionRepository.class.getDeclaredMethods())
                .extracting(Method::getName)
                .containsExactlyInAnyOrder("create", "findByAccountId", "findByTitle", "applyExperience");
        assertThat(ParticipantProgressionRepository.class.getDeclaredMethods())
                .allSatisfy(
                        method -> assertThat(method.getReturnType()).isNotEqualTo(ParticipantProgressionEntity.class));
    }

    private boolean applyAfter(CountDownLatch start, UUID accountId) throws InterruptedException {
        start.await();
        return progressions.applyExperience(accountId, 0, new BigDecimal("0.50"), (short) 1);
    }

    private UUID insertAccount() {
        UUID id = UUID.randomUUID();
        new JdbcTemplate(dataSource).update("INSERT INTO minduel.account (id,status) VALUES (?,'ACTIVE')", id);
        return id;
    }

    private void assertInvalid(UUID accountId, String experience, int title, long version) {
        assertThatThrownBy(() -> new JdbcTemplate(dataSource)
                        .update(
                                """
                        INSERT INTO minduel.participant_progression
                            (account_id,total_experience,title_index,version,updated_at)
                        VALUES (?,?,?,?,?)
                        """,
                                accountId,
                                new BigDecimal(experience),
                                title,
                                version,
                                ProgressionRepositoryMigrations.timestamp(UPDATED)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private static ParticipantProgression progression(UUID accountId, String experience, short title) {
        return new ParticipantProgression(accountId, new BigDecimal(experience), title, 0, UPDATED);
    }

    private static String migrationLocations() {
        Path current = Path.of("").toAbsolutePath();
        while (current != null) {
            Path application = current.resolve("backend/application/src/main/resources/db/migration");
            Path identity = current.resolve("backend/identity/src/main/resources/db/migration");
            Path catalogue = current.resolve("backend/catalogue/src/main/resources/db/migration");
            Path matchmaking = current.resolve("backend/matchmaking/src/main/resources/db/migration");
            Path battle = current.resolve("backend/battle/src/main/resources/db/migration");
            if (Files.isDirectory(application)
                    && Files.isDirectory(identity)
                    && Files.isDirectory(catalogue)
                    && Files.isDirectory(matchmaking)
                    && Files.isDirectory(battle)) {
                return locations(application, identity, catalogue, matchmaking, battle);
            }
            application = current.resolve("application/src/main/resources/db/migration");
            identity = current.resolve("identity/src/main/resources/db/migration");
            catalogue = current.resolve("catalogue/src/main/resources/db/migration");
            matchmaking = current.resolve("matchmaking/src/main/resources/db/migration");
            battle = current.resolve("battle/src/main/resources/db/migration");
            if (Files.isDirectory(application)
                    && Files.isDirectory(identity)
                    && Files.isDirectory(catalogue)
                    && Files.isDirectory(matchmaking)
                    && Files.isDirectory(battle)) {
                return locations(application, identity, catalogue, matchmaking, battle);
            }
            current = current.getParent();
        }
        throw new IllegalStateException("Cannot locate prerequisite database migrations");
    }

    private static String locations(Path application, Path identity, Path catalogue, Path matchmaking, Path battle) {
        return "filesystem:" + application.toAbsolutePath().toString().replace('\\', '/')
                + ",filesystem:" + identity.toAbsolutePath().toString().replace('\\', '/')
                + ",filesystem:" + catalogue.toAbsolutePath().toString().replace('\\', '/')
                + ",filesystem:" + matchmaking.toAbsolutePath().toString().replace('\\', '/')
                + ",filesystem:" + battle.toAbsolutePath().toString().replace('\\', '/')
                + ",classpath:db/migration";
    }

    private static final Instant UPDATED = Instant.parse("2026-07-18T12:00:00Z");

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @EntityScan(basePackageClasses = ParticipantProgressionEntity.class)
    @EnableJpaRepositories(basePackageClasses = SpringDataParticipantProgressionRepository.class)
    static class PersistenceTestConfiguration {}
}
