package com.minduel.safety.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minduel.safety.domain.ModerationAction;
import com.minduel.safety.domain.ModerationActionRepository;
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
@ContextConfiguration(classes = ModerationActionRepositoryTest.PersistenceTestConfiguration.class)
@Import(ModerationActionRepositoryAdapter.class)
@Testcontainers
class ModerationActionRepositoryTest {
    private static final DockerImageName POSTGRES_18 = DockerImageName.parse(
                    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938")
            .asCompatibleSubstituteFor("postgres");

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer(POSTGRES_18)
            .withDatabaseName("minduel_moderation_action_repository")
            .withUsername("postgres")
            .withPassword("test-only");

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        SafetyRepositoryMigrations.migrate(postgres);
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("spring.flyway.locations", ModerationActionRepositoryTest::migrationLocations);
        registry.add("spring.flyway.enabled", () -> "false");
    }

    @Autowired
    private ModerationActionRepositoryAdapter actions;

    @Autowired
    private DataSource dataSource;

    @Test
    void recordsAndQueriesEffectiveDomainActions() {
        Fixture fixture = insertCase();
        ModerationAction action = action(fixture, UUID.randomUUID());
        actions.record(action);
        assertThat(actions.findById(action.id())).contains(action);
        assertThat(actions.findCaseActions(fixture.caseId())).containsExactly(action);
        assertThat(actions.findTargetActions(fixture.targetId())).containsExactly(action);
        assertThat(actions.findEffectiveActions(fixture.targetId(), STARTS.plusSeconds(1)))
                .containsExactly(action);
        assertThat(actions.findEffectiveActions(fixture.targetId(), ENDS.plusSeconds(1)))
                .isEmpty();
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void foreignKeysTypeReasonAndTimeConstraintsAreEnforced() {
        Fixture fixture = insertCase();
        assertInvalid(UUID.randomUUID(), fixture.targetId(), "WARNING", "REASON", STARTS, null, fixture.actorId());
        assertInvalid(fixture.caseId(), UUID.randomUUID(), "WARNING", "REASON", STARTS, null, fixture.actorId());
        assertInvalid(fixture.caseId(), fixture.targetId(), "UNKNOWN", "REASON", STARTS, null, fixture.actorId());
        assertInvalid(fixture.caseId(), fixture.targetId(), "WARNING", " ", STARTS, null, fixture.actorId());
        assertInvalid(
                fixture.caseId(),
                fixture.targetId(),
                "WARNING",
                "REASON",
                STARTS,
                STARTS.minusSeconds(1),
                fixture.actorId());
        assertInvalid(fixture.caseId(), fixture.targetId(), "WARNING", "REASON", STARTS, null, UUID.randomUUID());
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void duplicateAndConcurrentIdentityAreForbidden() throws Exception {
        Fixture fixture = insertCase();
        UUID id = UUID.randomUUID();
        actions.record(action(fixture, id));
        assertThatThrownBy(() -> actions.record(action(fixture, id)))
                .isInstanceOf(DataIntegrityViolationException.class);

        Fixture concurrent = insertCase();
        UUID concurrentId = UUID.randomUUID();
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> recordAfter(start, action(concurrent, concurrentId)));
            var second = executor.submit(() -> recordAfter(start, action(concurrent, concurrentId)));
            start.countDown();
            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void recordedActionsRejectUpdatesAndDeletes() {
        ModerationAction action = actions.record(action(insertCase(), UUID.randomUUID()));
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        assertThatThrownBy(() -> jdbc.update(
                        "UPDATE minduel.moderation_action SET reason_code='CHANGED' WHERE id=?", action.id()))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("DELETE FROM minduel.moderation_action WHERE id=?", action.id()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void primaryQueriesHaveSupportingIndexes() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("SET enable_seqscan = off");
        assertThat(explain(jdbc, "WHERE case_id='00000000-0000-0000-0000-000000000001' " + "ORDER BY created_at DESC"))
                .contains("idx_moderation_action_case_created");
        assertThat(explain(
                        jdbc,
                        "WHERE target_account_id='00000000-0000-0000-0000-000000000001' " + "ORDER BY starts_at DESC"))
                .contains("idx_moderation_action_target_starts");
        assertThat(explain(jdbc, "WHERE action_type='SUSPENSION' ORDER BY starts_at DESC"))
                .contains("idx_moderation_action_type_starts");
    }

    @Test
    void immutableRepositoryBoundaryExposesOnlyDomainOperations() {
        assertThat(ModerationActionRepository.class.getDeclaredMethods())
                .extracting(Method::getName)
                .containsExactlyInAnyOrder(
                        "record", "findById", "findCaseActions", "findTargetActions", "findEffectiveActions");
        assertThat(ModerationActionRepository.class.getDeclaredMethods())
                .allSatisfy(method -> assertThat(method.getReturnType()).isNotEqualTo(ModerationActionEntity.class));
    }

    private boolean recordAfter(CountDownLatch start, ModerationAction action) throws InterruptedException {
        start.await();
        try {
            actions.record(action);
            return true;
        } catch (DataIntegrityViolationException expected) {
            return false;
        }
    }

    private void assertInvalid(
            UUID caseId, UUID target, String type, String reason, Instant starts, Instant ends, UUID actor) {
        assertThatThrownBy(() -> new JdbcTemplate(dataSource)
                        .update(
                                """
                        INSERT INTO minduel.moderation_action
                            (id,case_id,target_account_id,action_type,reason_code,
                             starts_at,ends_at,actor_id,created_at)
                        VALUES (?,?,?,?,?,?,?,?,?)
                        """,
                                UUID.randomUUID(),
                                caseId,
                                target,
                                type,
                                reason,
                                SafetyRepositoryMigrations.timestamp(starts),
                                SafetyRepositoryMigrations.timestamp(ends),
                                actor,
                                SafetyRepositoryMigrations.timestamp(CREATED)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private Fixture insertCase() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        UUID reporter = UUID.randomUUID();
        UUID target = UUID.randomUUID();
        UUID actor = UUID.randomUUID();
        UUID report = UUID.randomUUID();
        UUID moderationCase = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO minduel.account (id,status)
                VALUES (?,'ACTIVE'),(?,'ACTIVE'),(?,'ACTIVE')
                """, reporter, target, actor);
        jdbc.update("""
                INSERT INTO minduel.report
                    (id,reporter_account_id,target_account_id,reason_code,severity,status,created_at)
                VALUES (?,?,?,'ABUSE','HIGH','TRIAGED',?)
                """, report, reporter, target, SafetyRepositoryMigrations.timestamp(CREATED.minusSeconds(2)));
        jdbc.update(
                """
                INSERT INTO minduel.moderation_case
                    (id,primary_report_id,assigned_to,state,priority,version,opened_at,due_at)
                VALUES (?,?,?,'IN_REVIEW','HIGH',0,?,?)
                """,
                moderationCase,
                report,
                actor,
                SafetyRepositoryMigrations.timestamp(CREATED.minusSeconds(1)),
                SafetyRepositoryMigrations.timestamp(CREATED.plusSeconds(3600)));
        return new Fixture(moderationCase, target, actor);
    }

    private static ModerationAction action(Fixture fixture, UUID id) {
        return new ModerationAction(
                id,
                fixture.caseId(),
                fixture.targetId(),
                "SUSPENSION",
                "HARASSMENT",
                STARTS,
                ENDS,
                fixture.actorId(),
                CREATED);
    }

    private static String explain(JdbcTemplate jdbc, String predicate) {
        return String.join(
                "\n", jdbc.queryForList("EXPLAIN SELECT * FROM minduel.moderation_action " + predicate, String.class));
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

    private record Fixture(UUID caseId, UUID targetId, UUID actorId) {}

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @EntityScan(basePackageClasses = ModerationActionEntity.class)
    @EnableJpaRepositories(basePackageClasses = SpringDataModerationActionRepository.class)
    static class PersistenceTestConfiguration {}
}
