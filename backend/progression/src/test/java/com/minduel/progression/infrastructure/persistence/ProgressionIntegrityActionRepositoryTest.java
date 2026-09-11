package com.minduel.progression.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minduel.progression.domain.ProgressionIntegrityAction;
import com.minduel.progression.domain.ProgressionIntegrityActionRepository;
import java.lang.reflect.Method;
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
@ContextConfiguration(classes = ProgressionIntegrityActionRepositoryTest.PersistenceTestConfiguration.class)
@Import(ProgressionIntegrityActionRepositoryAdapter.class)
@Testcontainers
class ProgressionIntegrityActionRepositoryTest {
    private static final DockerImageName POSTGRES_18 = DockerImageName.parse(
                    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938")
            .asCompatibleSubstituteFor("postgres");

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer(POSTGRES_18)
            .withDatabaseName("minduel_progression_integrity_action_repository")
            .withUsername("postgres")
            .withPassword("test-only");

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        ProgressionRepositoryMigrations.migrate(postgres);
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("spring.flyway.locations", ProgressionIntegrityActionRepositoryTest::migrationLocations);
        registry.add("spring.flyway.enabled", () -> "false");
    }

    @Autowired
    private ProgressionIntegrityActionRepositoryAdapter actions;

    @Autowired
    private DataSource dataSource;

    @BeforeEach
    void cleanProgressionTables() {
        new JdbcTemplate(dataSource)
                .execute("TRUNCATE minduel.progression_integrity_action, minduel.experience_award, "
                        + "minduel.participant_progression CASCADE");
    }

    @Test
    void recordsAndQueriesDomainActions() {
        Fixture fixture = insertFixture();
        ProgressionIntegrityAction action = action(fixture, UUID.randomUUID(), "CORRECTION", fixture.approver());
        actions.record(action);
        assertThat(actions.findById(action.id())).contains(action);
        assertThat(actions.findAwardActions(fixture.awardId())).containsExactly(action);
        assertThat(actions.findRequestedActions(fixture.requester())).containsExactly(action);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void foreignKeysActionsReasonAndDualApprovalConstraintsAreEnforced() {
        Fixture fixture = insertFixture();
        assertInvalid(UUID.randomUUID(), "HOLD", "REVIEW", fixture.requester(), null);
        assertInvalid(fixture.awardId(), "HOLD", "REVIEW", UUID.randomUUID(), null);
        assertInvalid(fixture.awardId(), "UNKNOWN", "REVIEW", fixture.requester(), null);
        assertInvalid(fixture.awardId(), "HOLD", " ", fixture.requester(), null);
        assertInvalid(fixture.awardId(), "CORRECTION", "FIX", fixture.requester(), null);
        assertInvalid(fixture.awardId(), "CORRECTION", "FIX", fixture.requester(), fixture.requester());
        assertInvalid(fixture.awardId(), "HOLD", "REVIEW", fixture.requester(), fixture.requester());
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void duplicateAndConcurrentIdentityAreForbidden() throws Exception {
        Fixture fixture = insertFixture();
        UUID id = UUID.randomUUID();
        actions.record(action(fixture, id, "HOLD", null));
        assertThatThrownBy(() -> actions.record(action(fixture, id, "HOLD", null)))
                .isInstanceOf(DataIntegrityViolationException.class);

        Fixture concurrent = insertFixture();
        UUID concurrentId = UUID.randomUUID();
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> recordAfter(start, action(concurrent, concurrentId, "HOLD", null)));
            var second = executor.submit(() -> recordAfter(start, action(concurrent, concurrentId, "HOLD", null)));
            start.countDown();
            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void integrityActionsRejectUpdatesAndDeletes() {
        ProgressionIntegrityAction action = actions.record(action(insertFixture(), UUID.randomUUID(), "HOLD", null));
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        assertThatThrownBy(() -> jdbc.update(
                        "UPDATE minduel.progression_integrity_action SET reason_code='CHANGED' WHERE id=?",
                        action.id()))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(
                        () -> jdbc.update("DELETE FROM minduel.progression_integrity_action WHERE id=?", action.id()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void primaryQueriesHaveSupportingIndexes() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("SET enable_seqscan = off");
        assertThat(explain(
                        jdbc,
                        "WHERE experience_award_id='00000000-0000-0000-0000-000000000001' "
                                + "ORDER BY created_at DESC"))
                .contains("idx_progression_integrity_action_award_created");
        assertThat(explain(
                        jdbc,
                        "WHERE requested_by='00000000-0000-0000-0000-000000000001' " + "ORDER BY created_at DESC"))
                .contains("idx_progression_integrity_action_requester_created");
    }

    @Test
    void immutableRepositoryBoundaryExposesOnlyDomainOperations() {
        assertThat(ProgressionIntegrityActionRepository.class.getDeclaredMethods())
                .extracting(Method::getName)
                .containsExactlyInAnyOrder("record", "findById", "findAwardActions", "findRequestedActions");
        assertThat(ProgressionIntegrityActionRepository.class.getDeclaredMethods())
                .allSatisfy(method ->
                        assertThat(method.getReturnType()).isNotEqualTo(ProgressionIntegrityActionEntity.class));
    }

    private boolean recordAfter(CountDownLatch start, ProgressionIntegrityAction action) throws InterruptedException {
        start.await();
        try {
            actions.record(action);
            return true;
        } catch (DataIntegrityViolationException expected) {
            return false;
        }
    }

    private void assertInvalid(UUID award, String action, String reason, UUID requester, UUID approver) {
        assertThatThrownBy(() -> new JdbcTemplate(dataSource)
                        .update(
                                """
                        INSERT INTO minduel.progression_integrity_action
                            (id,experience_award_id,action,reason_code,requested_by,approved_by,created_at)
                        VALUES (?,?,?,?,?,?,?)
                        """,
                                UUID.randomUUID(),
                                award,
                                action,
                                reason,
                                requester,
                                approver,
                                ProgressionRepositoryMigrations.timestamp(CREATED)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private Fixture insertFixture() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        UUID requester = UUID.randomUUID();
        UUID approver = UUID.randomUUID();
        UUID accountA = first.toString().compareTo(second.toString()) < 0 ? first : second;
        UUID accountB = accountA.equals(first) ? second : first;
        UUID reservation = UUID.randomUUID();
        UUID battle = UUID.randomUUID();
        UUID award = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO minduel.account (id,status)
                VALUES (?,'ACTIVE'),(?,'ACTIVE'),(?,'ACTIVE'),(?,'ACTIVE')
                """, accountA, accountB, requester, approver);
        jdbc.update(
                """
                INSERT INTO minduel.match_reservation
                    (id,account_a_id,account_b_id,mode,language,algorithm_version,
                     score_components,lease_version,reserved_at,expires_at,state)
                VALUES (?,?,?,'RANDOM','en','matching-v1','{}',0,?,?,'ACCEPTED')
                """,
                reservation,
                accountA,
                accountB,
                ProgressionRepositoryMigrations.timestamp(CREATED.minusSeconds(300)),
                ProgressionRepositoryMigrations.timestamp(CREATED.plusSeconds(300)));
        jdbc.update(
                """
                INSERT INTO minduel.battle
                    (id,match_reservation_id,language,state,current_round,sequence,version,
                     battle_rule_version,scoring_rule_version,progression_rule_version,
                     created_at,started_at,completed_at)
                VALUES (?,?,'en','COMPLETED',10,100,1,'battle-v1','scoring-v1','progression-v1',?,?,?)
                """,
                battle,
                reservation,
                ProgressionRepositoryMigrations.timestamp(CREATED.minusSeconds(60)),
                ProgressionRepositoryMigrations.timestamp(CREATED.minusSeconds(50)),
                ProgressionRepositoryMigrations.timestamp(CREATED.minusSeconds(1)));
        jdbc.update("""
                INSERT INTO minduel.experience_award
                    (id,battle_id,account_id,amount,previous_total,new_total,status,rule_version,created_at)
                VALUES (?,?,?,0.50,10.00,10.50,'HELD','progression-v1',?)
                """, award, battle, accountA, ProgressionRepositoryMigrations.timestamp(CREATED));
        return new Fixture(award, requester, approver);
    }

    private static ProgressionIntegrityAction action(Fixture fixture, UUID id, String value, UUID approver) {
        return new ProgressionIntegrityAction(
                id, fixture.awardId(), value, "INTEGRITY_REVIEW", fixture.requester(), approver, CREATED);
    }

    private static String explain(JdbcTemplate jdbc, String predicate) {
        return String.join(
                "\n",
                jdbc.queryForList(
                        "EXPLAIN SELECT * FROM minduel.progression_integrity_action " + predicate, String.class));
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

    private record Fixture(UUID awardId, UUID requester, UUID approver) {}

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @EntityScan(basePackageClasses = ProgressionIntegrityActionEntity.class)
    @EnableJpaRepositories(basePackageClasses = SpringDataProgressionIntegrityActionRepository.class)
    static class PersistenceTestConfiguration {}
}
