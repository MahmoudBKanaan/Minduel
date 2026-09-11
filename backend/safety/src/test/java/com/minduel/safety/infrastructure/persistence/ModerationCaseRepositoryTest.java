package com.minduel.safety.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minduel.safety.domain.ModerationCase;
import com.minduel.safety.domain.ModerationCaseRepository;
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
@ContextConfiguration(classes = ModerationCaseRepositoryTest.PersistenceTestConfiguration.class)
@Import(ModerationCaseRepositoryAdapter.class)
@Testcontainers
class ModerationCaseRepositoryTest {
    private static final DockerImageName POSTGRES_18 = DockerImageName.parse(
                    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938")
            .asCompatibleSubstituteFor("postgres");

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer(POSTGRES_18)
            .withDatabaseName("minduel_moderation_case_repository")
            .withUsername("postgres")
            .withPassword("test-only");

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        SafetyRepositoryMigrations.migrate(postgres);
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("spring.flyway.locations", ModerationCaseRepositoryTest::migrationLocations);
        registry.add("spring.flyway.enabled", () -> "false");
    }

    @Autowired
    private ModerationCaseRepositoryAdapter cases;

    @Autowired
    private DataSource dataSource;

    @Test
    void opensAndQueriesDomainCases() {
        Fixture fixture = insertReport();
        ModerationCase moderationCase = moderationCase(fixture);
        cases.open(moderationCase);
        assertThat(cases.findById(moderationCase.id())).contains(moderationCase);
        assertThat(cases.findByPrimaryReportId(fixture.reportId())).contains(moderationCase);
        assertThat(cases.findQueue("OPEN", "HIGH")).contains(moderationCase);
        assertThat(cases.findAssignedCases(fixture.assignee(), "OPEN")).contains(moderationCase);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void foreignKeysStatePriorityVersionAndTimestampConstraintsAreEnforced() {
        Fixture fixture = insertReport();
        assertInvalid(UUID.randomUUID(), fixture.assignee(), "OPEN", "HIGH", 0, OPENED, DUE, null);
        assertInvalid(fixture.reportId(), UUID.randomUUID(), "OPEN", "HIGH", 0, OPENED, DUE, null);
        assertInvalid(fixture.reportId(), fixture.assignee(), "UNKNOWN", "HIGH", 0, OPENED, DUE, null);
        assertInvalid(fixture.reportId(), fixture.assignee(), "OPEN", "UNKNOWN", 0, OPENED, DUE, null);
        assertInvalid(fixture.reportId(), fixture.assignee(), "OPEN", "HIGH", -1, OPENED, DUE, null);
        assertInvalid(fixture.reportId(), fixture.assignee(), "OPEN", "HIGH", 0, OPENED, OPENED.minusSeconds(1), null);
        // CLOSED without closed_at is invalid
        assertInvalid(fixture.reportId(), fixture.assignee(), "CLOSED", "HIGH", 0, OPENED, DUE, null);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void oneCasePerPrimaryReportIsEnforced() {
        Fixture fixture = insertReport();
        cases.open(moderationCase(fixture));
        assertThatThrownBy(() -> cases.open(moderationCase(fixture)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void optimisticTransitionAllowsOneWriterAndWorkflowRejectsInvalidOrStaleChanges() throws Exception {
        ModerationCase moderationCase = cases.open(moderationCase(insertReport()));
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var triaged = executor.submit(() -> transitionAfter(start, moderationCase.id(), "TRIAGED"));
            var dismissed = executor.submit(() -> transitionAfter(start, moderationCase.id(), "CLOSED"));
            start.countDown();
            assertThat(Arrays.asList(triaged.get(), dismissed.get())).containsExactlyInAnyOrder(true, false);
        }
        assertThat(cases.transition(
                        moderationCase.id(), 0, "OPEN", "TRIAGED", "HIGH", moderationCase.assignedTo(), DUE, null))
                .isFalse();

        ModerationCase invalid = cases.open(moderationCase(insertReport()));
        assertThatThrownBy(() ->
                        cases.transition(invalid.id(), 0, "OPEN", "ACTIONED", "HIGH", invalid.assignedTo(), DUE, null))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void primaryQueriesHaveSupportingIndexes() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("SET enable_seqscan = off");
        assertThat(explain(jdbc, "WHERE state='OPEN' AND priority='HIGH' ORDER BY due_at"))
                .contains("idx_moderation_case_state_priority_due");
        assertThat(explain(
                        jdbc,
                        "WHERE assigned_to='00000000-0000-0000-0000-000000000001' "
                                + "AND state='OPEN' ORDER BY due_at"))
                .contains("idx_moderation_case_assignee_state");
        assertThat(explain(jdbc, "WHERE primary_report_id='00000000-0000-0000-0000-000000000001'"))
                .contains("uq_moderation_case_primary_report");
    }

    @Test
    void repositoryBoundaryExposesOnlyDomainOperations() {
        assertThat(ModerationCaseRepository.class.getDeclaredMethods())
                .extracting(Method::getName)
                .containsExactlyInAnyOrder(
                        "open", "findById", "findByPrimaryReportId", "findQueue", "findAssignedCases", "transition");
        assertThat(ModerationCaseRepository.class.getDeclaredMethods())
                .allSatisfy(method -> assertThat(method.getReturnType()).isNotEqualTo(ModerationCaseEntity.class));
    }

    private boolean transitionAfter(CountDownLatch start, UUID id, String nextState) throws InterruptedException {
        start.await();
        return cases.transition(
                id, 0, "OPEN", nextState, "HIGH", null, DUE, nextState.equals("CLOSED") ? CLOSED : null);
    }

    private void assertInvalid(
            UUID reportId,
            UUID assignedTo,
            String state,
            String priority,
            long version,
            Instant openedAt,
            Instant dueAt,
            Instant closedAt) {
        assertThatThrownBy(() -> new JdbcTemplate(dataSource)
                        .update(
                                """
                        INSERT INTO minduel.moderation_case
                            (id,primary_report_id,assigned_to,state,priority,version,opened_at,due_at,closed_at)
                        VALUES (?,?,?,?,?,?,?,?,?)
                        """,
                                UUID.randomUUID(),
                                reportId,
                                assignedTo,
                                state,
                                priority,
                                version,
                                SafetyRepositoryMigrations.timestamp(openedAt),
                                SafetyRepositoryMigrations.timestamp(dueAt),
                                SafetyRepositoryMigrations.timestamp(closedAt)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private Fixture insertReport() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        UUID reporter = UUID.randomUUID();
        UUID target = UUID.randomUUID();
        UUID assignee = UUID.randomUUID();
        UUID report = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO minduel.account (id,status)
                VALUES (?,'ACTIVE'),(?,'ACTIVE'),(?,'ACTIVE')
                """, reporter, target, assignee);
        jdbc.update("""
                INSERT INTO minduel.report
                    (id,reporter_account_id,target_account_id,reason_code,severity,status,created_at)
                VALUES (?,?,?,'ABUSE','HIGH','SUBMITTED',?)
                """, report, reporter, target, SafetyRepositoryMigrations.timestamp(OPENED.minusSeconds(1)));
        return new Fixture(report, assignee);
    }

    private static ModerationCase moderationCase(Fixture fixture) {
        return new ModerationCase(
                UUID.randomUUID(), fixture.reportId(), fixture.assignee(), "OPEN", "HIGH", 0, OPENED, DUE, null);
    }

    private static String explain(JdbcTemplate jdbc, String predicate) {
        return String.join(
                "\n", jdbc.queryForList("EXPLAIN SELECT * FROM minduel.moderation_case " + predicate, String.class));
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

    private static final Instant OPENED = Instant.parse("2026-07-18T12:00:00Z");
    private static final Instant DUE = OPENED.plusSeconds(3600);
    private static final Instant CLOSED = OPENED.plusSeconds(60);

    private record Fixture(UUID reportId, UUID assignee) {}

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @EntityScan(basePackageClasses = ModerationCaseEntity.class)
    @EnableJpaRepositories(basePackageClasses = SpringDataModerationCaseRepository.class)
    static class PersistenceTestConfiguration {}
}
