package com.minduel.safety.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minduel.safety.domain.Appeal;
import com.minduel.safety.domain.AppealRepository;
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
@ContextConfiguration(classes = AppealRepositoryTest.PersistenceTestConfiguration.class)
@Import(AppealRepositoryAdapter.class)
@Testcontainers
class AppealRepositoryTest {
    private static final DockerImageName POSTGRES_18 = DockerImageName.parse(
                    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938")
            .asCompatibleSubstituteFor("postgres");

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer(POSTGRES_18)
            .withDatabaseName("minduel_appeal_repository")
            .withUsername("postgres")
            .withPassword("test-only");

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        SafetyRepositoryMigrations.migrate(postgres);
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("spring.flyway.locations", AppealRepositoryTest::migrationLocations);
        registry.add("spring.flyway.enabled", () -> "false");
    }

    @Autowired
    private AppealRepositoryAdapter appeals;

    @Autowired
    private DataSource dataSource;

    @Test
    void submitsAndQueriesDomainAppealsWithoutPlaintextStatements() {
        Fixture fixture = insertAction();
        Appeal appeal = appeal(fixture, UUID.randomUUID());
        appeals.submit(appeal);
        assertThat(appeals.findById(appeal.id())).contains(appeal);
        assertThat(appeals.findActionAppeals(fixture.actionId())).containsExactly(appeal);
        assertThat(appeals.findAppellantAppeals(fixture.appellantId())).containsExactly(appeal);
        assertThat(appeals.findReviewQueue("SUBMITTED")).contains(appeal);
        assertThat(new JdbcTemplate(dataSource)
                        .queryForObject(
                                "SELECT statement_ciphertext FROM minduel.appeal WHERE id=?",
                                byte[].class,
                                appeal.id()))
                .containsExactly(1, 2, 3);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void foreignKeysStateDecisionAndReviewFieldConstraintsAreEnforced() {
        Fixture fixture = insertAction();
        assertInvalid(
                UUID.randomUUID(), fixture.appellantId(), new byte[] {1}, "SUBMITTED", null, SUBMITTED, null, null);
        assertInvalid(fixture.actionId(), UUID.randomUUID(), new byte[] {1}, "SUBMITTED", null, SUBMITTED, null, null);
        assertInvalid(
                fixture.actionId(), fixture.appellantId(), new byte[] {}, "SUBMITTED", null, SUBMITTED, null, null);
        assertInvalid(
                fixture.actionId(), fixture.appellantId(), new byte[] {1}, "UNKNOWN", null, SUBMITTED, null, null);
        assertInvalid(fixture.actionId(), fixture.appellantId(), new byte[] {1}, "UPHELD", null, SUBMITTED, null, null);
        assertInvalid(
                fixture.actionId(),
                fixture.appellantId(),
                new byte[] {1},
                "UPHELD",
                fixture.actorId(),
                SUBMITTED,
                SUBMITTED.minusSeconds(1),
                "UPHOLD");
        assertInvalid(
                fixture.actionId(),
                fixture.appellantId(),
                new byte[] {1},
                "UPHELD",
                fixture.actorId(),
                SUBMITTED,
                DECIDED,
                "UNKNOWN");
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void significantSanctionReviewerMustDifferFromOriginalActor() {
        Fixture fixture = insertAction();
        assertThatThrownBy(() -> new JdbcTemplate(dataSource)
                        .update(
                                """
                        INSERT INTO minduel.appeal
                            (id,moderation_action_id,appellant_account_id,statement_ciphertext,
                             state,reviewer_id,submitted_at,decided_at,decision)
                        VALUES (?,?,?,?,?,?,?,?,?)
                        """,
                                UUID.randomUUID(),
                                fixture.actionId(),
                                fixture.appellantId(),
                                new byte[] {1},
                                "UPHELD",
                                fixture.actorId(),
                                SafetyRepositoryMigrations.timestamp(SUBMITTED),
                                SafetyRepositoryMigrations.timestamp(DECIDED),
                                "UPHOLD"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void duplicateAndConcurrentIdentityAreForbidden() throws Exception {
        Fixture fixture = insertAction();
        UUID id = UUID.randomUUID();
        appeals.submit(appeal(fixture, id));
        assertThatThrownBy(() -> appeals.submit(appeal(fixture, id)))
                .isInstanceOf(DataIntegrityViolationException.class);

        Fixture concurrent = insertAction();
        UUID concurrentId = UUID.randomUUID();
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> submitAfter(start, appeal(concurrent, concurrentId)));
            var second = executor.submit(() -> submitAfter(start, appeal(concurrent, concurrentId)));
            start.countDown();
            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void optimisticDecideAllowsOneWriterAndRejectsStaleOrInvalidValues() throws Exception {
        Appeal appeal = appeals.submit(appeal(insertAction(), UUID.randomUUID()));
        Fixture independentReviewer = insertAccountsOnly();
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var upheld = executor.submit(
                    () -> decideAfter(start, appeal.id(), "UPHELD", independentReviewer.reviewerId(), "UPHOLD"));
            var overturned = executor.submit(
                    () -> decideAfter(start, appeal.id(), "OVERTURNED", independentReviewer.reviewerId(), "OVERTURN"));
            start.countDown();
            assertThat(Arrays.asList(upheld.get(), overturned.get())).containsExactlyInAnyOrder(true, false);
        }
        assertThat(appeals.decide(
                        appeal.id(), "SUBMITTED", "OVERTURNED", independentReviewer.reviewerId(), DECIDED, "OVERTURN"))
                .isFalse();
        assertThat(appeals.decide(
                        appeal.id(), "UPHELD", "UNKNOWN", independentReviewer.reviewerId(), DECIDED, "UPHOLD"))
                .isFalse();
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void primaryQueriesHaveSupportingIndexes() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("SET enable_seqscan = off");
        assertThat(explain(
                        jdbc,
                        "WHERE moderation_action_id='00000000-0000-0000-0000-000000000001' "
                                + "ORDER BY submitted_at DESC"))
                .contains("idx_appeal_action_submitted");
        assertThat(explain(
                        jdbc,
                        "WHERE appellant_account_id='00000000-0000-0000-0000-000000000001' "
                                + "ORDER BY submitted_at DESC"))
                .contains("idx_appeal_appellant_submitted");
        assertThat(explain(jdbc, "WHERE state='SUBMITTED' ORDER BY submitted_at"))
                .contains("idx_appeal_state_submitted");
    }

    @Test
    void repositoryBoundaryExposesOnlyDomainOperations() {
        assertThat(AppealRepository.class.getDeclaredMethods())
                .extracting(Method::getName)
                .containsExactlyInAnyOrder(
                        "submit", "findById", "findActionAppeals", "findAppellantAppeals", "findReviewQueue", "decide");
        assertThat(AppealRepository.class.getDeclaredMethods())
                .allSatisfy(method -> assertThat(method.getReturnType()).isNotEqualTo(AppealEntity.class));
    }

    private boolean submitAfter(CountDownLatch start, Appeal appeal) throws InterruptedException {
        start.await();
        try {
            appeals.submit(appeal);
            return true;
        } catch (DataIntegrityViolationException expected) {
            return false;
        }
    }

    private boolean decideAfter(CountDownLatch start, UUID appealId, String nextState, UUID reviewerId, String decision)
            throws InterruptedException {
        start.await();
        return appeals.decide(appealId, "SUBMITTED", nextState, reviewerId, DECIDED, decision);
    }

    private void assertInvalid(
            UUID actionId,
            UUID appellantId,
            byte[] statement,
            String state,
            UUID reviewerId,
            Instant submittedAt,
            Instant decidedAt,
            String decision) {
        assertThatThrownBy(() -> new JdbcTemplate(dataSource)
                        .update(
                                """
                        INSERT INTO minduel.appeal
                            (id,moderation_action_id,appellant_account_id,statement_ciphertext,
                             state,reviewer_id,submitted_at,decided_at,decision)
                        VALUES (?,?,?,?,?,?,?,?,?)
                        """,
                                UUID.randomUUID(),
                                actionId,
                                appellantId,
                                statement,
                                state,
                                reviewerId,
                                SafetyRepositoryMigrations.timestamp(submittedAt),
                                SafetyRepositoryMigrations.timestamp(decidedAt),
                                decision))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private Fixture insertAction() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        UUID reporter = UUID.randomUUID();
        UUID target = UUID.randomUUID();
        UUID actor = UUID.randomUUID();
        UUID appellant = UUID.randomUUID();
        UUID report = UUID.randomUUID();
        UUID moderationCase = UUID.randomUUID();
        UUID action = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO minduel.account (id,status)
                VALUES (?,'ACTIVE'),(?,'ACTIVE'),(?,'ACTIVE'),(?,'ACTIVE')
                """, reporter, target, actor, appellant);
        jdbc.update("""
                INSERT INTO minduel.report
                    (id,reporter_account_id,target_account_id,reason_code,severity,status,created_at)
                VALUES (?,?,?,'ABUSE','HIGH','TRIAGED',?)
                """, report, reporter, target, SafetyRepositoryMigrations.timestamp(CREATED.minusSeconds(3)));
        jdbc.update(
                """
                INSERT INTO minduel.moderation_case
                    (id,primary_report_id,assigned_to,state,priority,version,opened_at,due_at)
                VALUES (?,?,?,'IN_REVIEW','HIGH',0,?,?)
                """,
                moderationCase,
                report,
                actor,
                SafetyRepositoryMigrations.timestamp(CREATED.minusSeconds(2)),
                SafetyRepositoryMigrations.timestamp(CREATED.plusSeconds(3600)));
        jdbc.update(
                """
                INSERT INTO minduel.moderation_action
                    (id,case_id,target_account_id,action_type,reason_code,starts_at,ends_at,actor_id,created_at)
                VALUES (?,?,?,'SUSPENSION','HARASSMENT',?,?,?,?)
                """,
                action,
                moderationCase,
                target,
                SafetyRepositoryMigrations.timestamp(STARTS),
                SafetyRepositoryMigrations.timestamp(ENDS),
                actor,
                SafetyRepositoryMigrations.timestamp(CREATED.minusSeconds(1)));
        return new Fixture(action, appellant, actor);
    }

    private Fixture insertAccountsOnly() {
        UUID reviewer = UUID.randomUUID();
        new JdbcTemplate(dataSource).update("INSERT INTO minduel.account (id,status) VALUES (?,'ACTIVE')", reviewer);
        return new Fixture(null, null, reviewer);
    }

    private static Appeal appeal(Fixture fixture, UUID id) {
        return new Appeal(
                id,
                fixture.actionId(),
                fixture.appellantId(),
                new byte[] {1, 2, 3},
                "SUBMITTED",
                null,
                SUBMITTED,
                null,
                null);
    }

    private static String explain(JdbcTemplate jdbc, String predicate) {
        return String.join("\n", jdbc.queryForList("EXPLAIN SELECT * FROM minduel.appeal " + predicate, String.class));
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

    private static final Instant CREATED = Instant.parse("2026-07-18T12:00:00Z");
    private static final Instant STARTS = CREATED.plusSeconds(1);
    private static final Instant ENDS = STARTS.plusSeconds(3600);
    private static final Instant SUBMITTED = CREATED.plusSeconds(2);
    private static final Instant DECIDED = SUBMITTED.plusSeconds(30);

    /**
     * Fixture for appeals. When only a reviewer account is needed, {@code actionId} and
     * {@code appellantId} may be null and {@code actorId} holds the reviewer id.
     */
    private record Fixture(UUID actionId, UUID appellantId, UUID actorId) {
        UUID reviewerId() {
            return actorId;
        }
    }

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @EntityScan(basePackageClasses = AppealEntity.class)
    @EnableJpaRepositories(basePackageClasses = SpringDataAppealRepository.class)
    static class PersistenceTestConfiguration {}
}
