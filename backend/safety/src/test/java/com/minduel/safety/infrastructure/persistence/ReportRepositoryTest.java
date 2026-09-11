package com.minduel.safety.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minduel.safety.domain.Report;
import com.minduel.safety.domain.ReportRepository;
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
@ContextConfiguration(classes = ReportRepositoryTest.PersistenceTestConfiguration.class)
@Import(ReportRepositoryAdapter.class)
@Testcontainers
class ReportRepositoryTest {
    private static final DockerImageName POSTGRES_18 = DockerImageName.parse(
                    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938")
            .asCompatibleSubstituteFor("postgres");

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer(POSTGRES_18)
            .withDatabaseName("minduel_report_repository")
            .withUsername("postgres")
            .withPassword("test-only");

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        SafetyRepositoryMigrations.migrate(postgres);
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("spring.flyway.locations", ReportRepositoryTest::migrationLocations);
        registry.add("spring.flyway.enabled", () -> "false");
    }

    @Autowired
    private ReportRepositoryAdapter reports;

    @Autowired
    private DataSource dataSource;

    @Test
    void submitsAndQueriesDomainReportsWithoutPlaintextNotes() {
        Accounts accounts = insertAccounts();
        Report report = report(accounts, UUID.randomUUID());
        reports.submit(report);
        assertThat(reports.findById(report.id())).contains(report);
        assertThat(reports.findTargetReports(accounts.target())).containsExactly(report);
        assertThat(reports.findModerationQueue("SUBMITTED", "HIGH")).contains(report);
        assertThat(new JdbcTemplate(dataSource)
                        .queryForObject(
                                "SELECT note_ciphertext FROM minduel.report WHERE id=?", byte[].class, report.id()))
                .containsExactly(1, 2, 3);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void foreignKeysDistinctAccountsReasonSeverityAndStatusConstraintsAreEnforced() {
        Accounts accounts = insertAccounts();
        assertInvalid(UUID.randomUUID(), accounts.target(), null, "ABUSE", "HIGH", "SUBMITTED");
        assertInvalid(accounts.reporter(), UUID.randomUUID(), null, "ABUSE", "HIGH", "SUBMITTED");
        assertInvalid(accounts.reporter(), accounts.reporter(), null, "ABUSE", "HIGH", "SUBMITTED");
        assertInvalid(accounts.reporter(), accounts.target(), UUID.randomUUID(), "ABUSE", "HIGH", "SUBMITTED");
        assertInvalid(accounts.reporter(), accounts.target(), null, " ", "HIGH", "SUBMITTED");
        assertInvalid(accounts.reporter(), accounts.target(), null, "ABUSE", "UNKNOWN", "SUBMITTED");
        assertInvalid(accounts.reporter(), accounts.target(), null, "ABUSE", "HIGH", "UNKNOWN");
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void duplicateAndConcurrentIdentityAreForbidden() throws Exception {
        Accounts accounts = insertAccounts();
        UUID id = UUID.randomUUID();
        reports.submit(report(accounts, id));
        assertThatThrownBy(() -> reports.submit(report(accounts, id)))
                .isInstanceOf(DataIntegrityViolationException.class);

        Accounts concurrentAccounts = insertAccounts();
        UUID concurrentId = UUID.randomUUID();
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> submitAfter(start, report(concurrentAccounts, concurrentId)));
            var second = executor.submit(() -> submitAfter(start, report(concurrentAccounts, concurrentId)));
            start.countDown();
            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void expectedStatusTransitionAllowsOneWriterAndRejectsStaleOrInvalidValues() throws Exception {
        Report report = reports.submit(report(insertAccounts(), UUID.randomUUID()));
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var triaged = executor.submit(() -> transitionAfter(start, report.id(), "TRIAGED"));
            var dismissed = executor.submit(() -> transitionAfter(start, report.id(), "DISMISSED"));
            start.countDown();
            assertThat(Arrays.asList(triaged.get(), dismissed.get())).containsExactlyInAnyOrder(true, false);
        }
        assertThat(reports.transition(report.id(), "SUBMITTED", "TRIAGED", "HIGH"))
                .isFalse();
        assertThat(reports.transition(report.id(), "TRIAGED", "UNKNOWN", "HIGH"))
                .isFalse();
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void primaryQueriesHaveSupportingIndexes() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("SET enable_seqscan = off");
        assertThat(explain(jdbc, "WHERE status='SUBMITTED' AND severity='HIGH' ORDER BY created_at"))
                .contains("idx_report_status_severity_created");
        assertThat(explain(
                        jdbc,
                        "WHERE target_account_id='00000000-0000-0000-0000-000000000001' " + "ORDER BY created_at DESC"))
                .contains("idx_report_target_created");
    }

    @Test
    void repositoryBoundaryExposesOnlyDomainOperations() {
        assertThat(ReportRepository.class.getDeclaredMethods())
                .extracting(Method::getName)
                .containsExactlyInAnyOrder(
                        "submit", "findById", "findTargetReports", "findModerationQueue", "transition");
        assertThat(ReportRepository.class.getDeclaredMethods())
                .allSatisfy(method -> assertThat(method.getReturnType()).isNotEqualTo(ReportEntity.class));
    }

    private boolean submitAfter(CountDownLatch start, Report report) throws InterruptedException {
        start.await();
        try {
            reports.submit(report);
            return true;
        } catch (DataIntegrityViolationException expected) {
            return false;
        }
    }

    private boolean transitionAfter(CountDownLatch start, UUID reportId, String nextStatus)
            throws InterruptedException {
        start.await();
        return reports.transition(reportId, "SUBMITTED", nextStatus, "HIGH");
    }

    private Accounts insertAccounts() {
        UUID reporter = UUID.randomUUID();
        UUID target = UUID.randomUUID();
        new JdbcTemplate(dataSource)
                .update("INSERT INTO minduel.account (id,status) VALUES (?,'ACTIVE'),(?,'ACTIVE')", reporter, target);
        return new Accounts(reporter, target);
    }

    private void assertInvalid(UUID reporter, UUID target, UUID battle, String reason, String severity, String status) {
        assertThatThrownBy(() -> new JdbcTemplate(dataSource)
                        .update(
                                """
                        INSERT INTO minduel.report
                            (id,reporter_account_id,target_account_id,battle_id,reason_code,
                             note_ciphertext,severity,status,created_at)
                        VALUES (?,?,?,?,?,?,?,?,?)
                        """,
                                UUID.randomUUID(),
                                reporter,
                                target,
                                battle,
                                reason,
                                new byte[] {1},
                                severity,
                                status,
                                SafetyRepositoryMigrations.timestamp(CREATED)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private static Report report(Accounts accounts, UUID id) {
        return new Report(
                id,
                accounts.reporter(),
                accounts.target(),
                null,
                "ABUSE",
                new byte[] {1, 2, 3},
                "HIGH",
                "SUBMITTED",
                CREATED);
    }

    private static String explain(JdbcTemplate jdbc, String predicate) {
        return String.join("\n", jdbc.queryForList("EXPLAIN SELECT * FROM minduel.report " + predicate, String.class));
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

    private record Accounts(UUID reporter, UUID target) {}

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @EntityScan(basePackageClasses = ReportEntity.class)
    @EnableJpaRepositories(basePackageClasses = SpringDataReportRepository.class)
    static class PersistenceTestConfiguration {}
}
