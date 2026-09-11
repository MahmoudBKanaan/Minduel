package com.minduel.progression.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minduel.progression.domain.ExperienceAward;
import com.minduel.progression.domain.ExperienceAwardRepository;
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
@ContextConfiguration(classes = ExperienceAwardRepositoryTest.PersistenceTestConfiguration.class)
@Import(ExperienceAwardRepositoryAdapter.class)
@Testcontainers
class ExperienceAwardRepositoryTest {
    private static final DockerImageName POSTGRES_18 = DockerImageName.parse(
                    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938")
            .asCompatibleSubstituteFor("postgres");

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer(POSTGRES_18)
            .withDatabaseName("minduel_experience_award_repository")
            .withUsername("postgres")
            .withPassword("test-only");

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        ProgressionRepositoryMigrations.migrate(postgres);
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("spring.flyway.locations", ExperienceAwardRepositoryTest::migrationLocations);
        registry.add("spring.flyway.enabled", () -> "false");
    }

    @Autowired
    private ExperienceAwardRepositoryAdapter awards;

    @Autowired
    private DataSource dataSource;

    @BeforeEach
    void cleanProgressionTables() {
        new JdbcTemplate(dataSource)
                .execute("TRUNCATE minduel.progression_integrity_action, minduel.experience_award, "
                        + "minduel.participant_progression CASCADE");
    }

    @Test
    void createsAndQueriesDomainAwards() {
        Fixture fixture = insertBattle();
        ExperienceAward award = award(fixture);
        awards.create(award);
        assertThat(awards.findByBattleAndAccount(fixture.battleId(), fixture.accountId()))
                .contains(award);
        assertThat(awards.findAccountAwards(fixture.accountId())).containsExactly(award);
        assertThat(awards.findPendingAwards()).contains(award);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void foreignKeysAmountTotalsStatusRuleAndTimestampConstraintsAreEnforced() {
        Fixture fixture = insertBattle();
        assertInvalid(fixture.withBattleId(UUID.randomUUID()), "0.50", "10.00", "10.50", "PENDING", CREATED, null);
        assertInvalid(fixture.withAccountId(UUID.randomUUID()), "0.50", "10.00", "10.50", "PENDING", CREATED, null);
        assertInvalid(fixture, "-0.01", "10.00", "9.99", "PENDING", CREATED, null);
        assertInvalid(fixture, "1.01", "10.00", "11.01", "PENDING", CREATED, null);
        assertInvalid(fixture, "0.50", "10.00", "10.60", "PENDING", CREATED, null);
        assertInvalid(fixture, "0.50", "10.00", "10.50", "UNKNOWN", CREATED, null);
        assertInvalid(fixture, "0.50", "10.00", "10.50", "APPLIED", CREATED, CREATED.minusSeconds(1));
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void duplicateAndConcurrentBattleAccountAwardsAreForbidden() throws Exception {
        Fixture fixture = insertBattle();
        awards.create(award(fixture));
        assertThatThrownBy(() -> awards.create(award(fixture))).isInstanceOf(DataIntegrityViolationException.class);

        Fixture concurrent = insertBattle();
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> createAfter(start, award(concurrent)));
            var second = executor.submit(() -> createAfter(start, award(concurrent)));
            start.countDown();
            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void expectedStatusTransitionAllowsOneWriterAndRejectsStaleOrInvalidState() throws Exception {
        ExperienceAward award = awards.create(award(insertBattle()));
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var applied = executor.submit(() -> transitionAfter(start, award.id(), "APPLIED"));
            var held = executor.submit(() -> transitionAfter(start, award.id(), "HELD"));
            start.countDown();
            assertThat(Arrays.asList(applied.get(), held.get())).containsExactlyInAnyOrder(true, false);
        }
        assertThat(awards.transition(award.id(), "PENDING", "APPLIED", APPLIED)).isFalse();
        assertThat(awards.transition(award.id(), "APPLIED", "UNKNOWN", APPLIED)).isFalse();
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void primaryQueriesHaveSupportingIndexes() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("SET enable_seqscan = off");
        assertThat(explain(
                        jdbc,
                        "WHERE battle_id='00000000-0000-0000-0000-000000000001' "
                                + "AND account_id='00000000-0000-0000-0000-000000000002'"))
                .containsAnyOf("uq_experience_award_battle_account", "idx_experience_award_account_created");
        assertThat(explain(
                        jdbc, "WHERE account_id='00000000-0000-0000-0000-000000000001' " + "ORDER BY created_at DESC"))
                .contains("idx_experience_award_account_created");
        assertThat(explain(jdbc, "WHERE status='PENDING' ORDER BY created_at"))
                .contains("idx_experience_award_status_created");
    }

    @Test
    void repositoryBoundaryExposesOnlyDomainOperations() {
        assertThat(ExperienceAwardRepository.class.getDeclaredMethods())
                .extracting(Method::getName)
                .containsExactlyInAnyOrder(
                        "create", "findByBattleAndAccount", "findAccountAwards", "findPendingAwards", "transition");
        assertThat(ExperienceAwardRepository.class.getDeclaredMethods())
                .allSatisfy(method -> assertThat(method.getReturnType()).isNotEqualTo(ExperienceAwardEntity.class));
    }

    private boolean createAfter(CountDownLatch start, ExperienceAward award) throws InterruptedException {
        start.await();
        try {
            awards.create(award);
            return true;
        } catch (DataIntegrityViolationException expected) {
            return false;
        }
    }

    private boolean transitionAfter(CountDownLatch start, UUID awardId, String nextStatus) throws InterruptedException {
        start.await();
        return awards.transition(awardId, "PENDING", nextStatus, nextStatus.equals("APPLIED") ? APPLIED : null);
    }

    private void assertInvalid(
            Fixture fixture,
            String amount,
            String previous,
            String next,
            String status,
            Instant createdAt,
            Instant appliedAt) {
        assertThatThrownBy(() -> new JdbcTemplate(dataSource)
                        .update(
                                """
                        INSERT INTO minduel.experience_award
                            (id,battle_id,account_id,amount,previous_total,new_total,status,
                             rule_version,created_at,applied_at)
                        VALUES (?,?,?,?,?,?,?,?,?,?)
                        """,
                                UUID.randomUUID(),
                                fixture.battleId(),
                                fixture.accountId(),
                                new BigDecimal(amount),
                                new BigDecimal(previous),
                                new BigDecimal(next),
                                status,
                                "progression-v1",
                                ProgressionRepositoryMigrations.timestamp(createdAt),
                                ProgressionRepositoryMigrations.timestamp(appliedAt)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private Fixture insertBattle() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        UUID accountA = first.toString().compareTo(second.toString()) < 0 ? first : second;
        UUID accountB = accountA.equals(first) ? second : first;
        UUID reservation = UUID.randomUUID();
        UUID battle = UUID.randomUUID();
        jdbc.update("INSERT INTO minduel.account (id,status) VALUES (?,'ACTIVE'),(?,'ACTIVE')", accountA, accountB);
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
        return new Fixture(battle, accountA);
    }

    private static ExperienceAward award(Fixture fixture) {
        return new ExperienceAward(
                UUID.randomUUID(),
                fixture.battleId(),
                fixture.accountId(),
                new BigDecimal("0.50"),
                new BigDecimal("10.00"),
                new BigDecimal("10.50"),
                "PENDING",
                "progression-v1",
                CREATED,
                null);
    }

    private static String explain(JdbcTemplate jdbc, String predicate) {
        return String.join(
                "\n", jdbc.queryForList("EXPLAIN SELECT * FROM minduel.experience_award " + predicate, String.class));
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
    private static final Instant APPLIED = CREATED.plusSeconds(1);

    private record Fixture(UUID battleId, UUID accountId) {
        Fixture withBattleId(UUID replacement) {
            return new Fixture(replacement, accountId);
        }

        Fixture withAccountId(UUID replacement) {
            return new Fixture(battleId, replacement);
        }
    }

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @EntityScan(basePackageClasses = ExperienceAwardEntity.class)
    @EnableJpaRepositories(basePackageClasses = SpringDataExperienceAwardRepository.class)
    static class PersistenceTestConfiguration {}
}
