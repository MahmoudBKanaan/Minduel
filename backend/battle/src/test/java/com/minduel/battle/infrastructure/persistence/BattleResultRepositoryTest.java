package com.minduel.battle.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minduel.battle.domain.BattleResult;
import com.minduel.battle.domain.BattleResultRepository;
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
@ContextConfiguration(classes = BattleResultRepositoryTest.PersistenceTestConfiguration.class)
@Import(BattleResultRepositoryAdapter.class)
@Testcontainers
class BattleResultRepositoryTest {
    private static final DockerImageName POSTGRES_18 = DockerImageName.parse(
                    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938")
            .asCompatibleSubstituteFor("postgres");

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer(POSTGRES_18)
            .withDatabaseName("minduel_battle_result_repository")
            .withUsername("postgres")
            .withPassword("test-only");

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        BattleRepositoryMigrations.migrate(postgres);
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("spring.flyway.locations", BattleResultRepositoryTest::migrationLocations);
        registry.add("spring.flyway.enabled", () -> false);
    }

    @Autowired
    private BattleResultRepositoryAdapter results;

    @Autowired
    private DataSource dataSource;

    @Test
    void finalizesAndQueriesDomainResults() {
        Fixture fixture = insertBattle();
        BattleResult result = result(fixture);
        results.finalizeResult(result);
        assertThat(results.findByBattleId(fixture.battleId())).contains(result);
        assertThat(results.findWonByAccount(fixture.accountA())).containsExactly(result);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void scoreStrikePenaltyAdjustmentOutcomeAndForeignKeyConstraintsAreEnforced() {
        Fixture fixture = insertBattle();
        assertInvalid(fixture, -1, 50, 0, 0, 0, 0, 0, 50, "ACCOUNT_A_WIN", fixture.accountA());
        assertInvalid(fixture, 101, 50, 0, 0, 0, 0, 100, 50, "ACCOUNT_A_WIN", fixture.accountA());
        assertInvalid(fixture, 50, 50, 11, 0, 0, 0, 50, 50, "ACCOUNT_A_WIN", fixture.accountA());
        assertInvalid(fixture, 50, 50, 0, 0, 5, 0, 45, 50, "ACCOUNT_A_WIN", fixture.accountA());
        assertInvalid(fixture, 50, 50, 0, 0, 10, 0, 50, 50, "ACCOUNT_A_WIN", fixture.accountA());
        assertInvalid(fixture, 50, 50, 0, 0, 0, 0, 50, 50, "DRAW", fixture.accountA());
        assertInvalid(fixture, 50, 50, 0, 0, 0, 0, 50, 50, "UNKNOWN", null);
        assertInvalid(
                fixture.withBattleId(UUID.randomUUID()),
                50,
                50,
                0,
                0,
                0,
                0,
                50,
                50,
                "ACCOUNT_A_WIN",
                fixture.accountA());
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void duplicateAndConcurrentFinalizationAllowExactlyOneResult() throws Exception {
        Fixture fixture = insertBattle();
        results.finalizeResult(result(fixture));
        assertThatThrownBy(() -> results.finalizeResult(result(fixture)))
                .isInstanceOf(DataIntegrityViolationException.class);

        Fixture concurrent = insertBattle();
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> finalizeAfter(start, result(concurrent)));
            var second = executor.submit(() -> finalizeAfter(start, result(concurrent)));
            start.countDown();
            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void finalizedResultRejectsUpdatesAndDeletes() {
        BattleResult result = results.finalizeResult(result(insertBattle()));
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        assertThatThrownBy(() -> jdbc.update("UPDATE minduel.battle_result SET outcome='DRAW' WHERE id=?", result.id()))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("DELETE FROM minduel.battle_result WHERE id=?", result.id()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void primaryQueriesHaveSupportingIndexes() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("SET enable_seqscan = off");
        assertThat(explain(jdbc, "WHERE battle_id='00000000-0000-0000-0000-000000000001'"))
                .contains("uq_battle_result_battle");
        assertThat(explain(
                        jdbc,
                        "WHERE winner_account_id='00000000-0000-0000-0000-000000000001' "
                                + "ORDER BY finalised_at DESC"))
                .contains("idx_battle_result_winner_finalised");
    }

    @Test
    void repositoryBoundaryExposesOnlyFinalizationAndDomainQueries() {
        assertThat(BattleResultRepository.class.getDeclaredMethods())
                .extracting(Method::getName)
                .containsExactlyInAnyOrder("finalizeResult", "findByBattleId", "findWonByAccount");
        assertThat(BattleResultRepository.class.getDeclaredMethods())
                .allSatisfy(method -> assertThat(method.getReturnType()).isNotEqualTo(BattleResultEntity.class));
    }

    private boolean finalizeAfter(CountDownLatch start, BattleResult result) throws InterruptedException {
        start.await();
        try {
            results.finalizeResult(result);
            return true;
        } catch (DataIntegrityViolationException expected) {
            return false;
        }
    }

    private void assertInvalid(
            Fixture fixture,
            int aRaw,
            int bRaw,
            int aStrikes,
            int bStrikes,
            int aPenalty,
            int bPenalty,
            int aAdjusted,
            int bAdjusted,
            String outcome,
            UUID winner) {
        assertThatThrownBy(() -> new JdbcTemplate(dataSource)
                        .update(
                                """
                        INSERT INTO minduel.battle_result
                            (id,battle_id,outcome,finalised_at,rule_version,account_a_raw,account_b_raw,
                             account_a_strikes,account_b_strikes,account_a_penalty,account_b_penalty,
                             account_a_adjusted,account_b_adjusted,winner_account_id)
                        VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                        """,
                                UUID.randomUUID(),
                                fixture.battleId(),
                                outcome,
                                java.sql.Timestamp.from(FINALISED),
                                "scoring-v1",
                                aRaw,
                                bRaw,
                                aStrikes,
                                bStrikes,
                                aPenalty,
                                bPenalty,
                                aAdjusted,
                                bAdjusted,
                                winner))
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
                java.sql.Timestamp.from(FINALISED.minusSeconds(600)),
                java.sql.Timestamp.from(FINALISED.minusSeconds(300)));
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
                java.sql.Timestamp.from(FINALISED.minusSeconds(500)),
                java.sql.Timestamp.from(FINALISED.minusSeconds(450)),
                java.sql.Timestamp.from(FINALISED.minusSeconds(1)));
        return new Fixture(battle, accountA, accountB);
    }

    private static BattleResult result(Fixture fixture) {
        return new BattleResult(
                UUID.randomUUID(),
                fixture.battleId(),
                "ACCOUNT_A_WIN",
                FINALISED,
                "scoring-v1",
                (short) 80,
                (short) 70,
                (short) 1,
                (short) 0,
                (short) 10,
                (short) 0,
                (short) 70,
                (short) 70,
                fixture.accountA());
    }

    private static String explain(JdbcTemplate jdbc, String predicate) {
        return String.join(
                "\n", jdbc.queryForList("EXPLAIN SELECT * FROM minduel.battle_result " + predicate, String.class));
    }

    private static String migrationLocations() {
        Path current = Path.of("").toAbsolutePath();
        while (current != null) {
            Path application = current.resolve("backend/application/src/main/resources/db/migration");
            Path identity = current.resolve("backend/identity/src/main/resources/db/migration");
            Path catalogue = current.resolve("backend/catalogue/src/main/resources/db/migration");
            Path matchmaking = current.resolve("backend/matchmaking/src/main/resources/db/migration");
            if (Files.isDirectory(application)
                    && Files.isDirectory(identity)
                    && Files.isDirectory(catalogue)
                    && Files.isDirectory(matchmaking)) {
                return locations(application, identity, catalogue, matchmaking);
            }
            application = current.resolve("application/src/main/resources/db/migration");
            identity = current.resolve("identity/src/main/resources/db/migration");
            catalogue = current.resolve("catalogue/src/main/resources/db/migration");
            matchmaking = current.resolve("matchmaking/src/main/resources/db/migration");
            if (Files.isDirectory(application)
                    && Files.isDirectory(identity)
                    && Files.isDirectory(catalogue)
                    && Files.isDirectory(matchmaking)) {
                return locations(application, identity, catalogue, matchmaking);
            }
            current = current.getParent();
        }
        throw new IllegalStateException("Cannot locate prerequisite database migrations");
    }

    private static String locations(Path application, Path identity, Path catalogue, Path matchmaking) {
        return "filesystem:" + application.toAbsolutePath().toString().replace('\\', '/')
                + ",filesystem:" + identity.toAbsolutePath().toString().replace('\\', '/')
                + ",filesystem:" + catalogue.toAbsolutePath().toString().replace('\\', '/')
                + ",filesystem:" + matchmaking.toAbsolutePath().toString().replace('\\', '/')
                + ",classpath:db/migration";
    }

    private static final Instant FINALISED = Instant.parse("2026-07-18T12:00:00Z");

    private record Fixture(UUID battleId, UUID accountA, UUID accountB) {
        Fixture withBattleId(UUID replacement) {
            return new Fixture(replacement, accountA, accountB);
        }
    }

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @EntityScan(basePackageClasses = BattleResultEntity.class)
    @EnableJpaRepositories(basePackageClasses = SpringDataBattleResultRepository.class)
    static class PersistenceTestConfiguration {}
}
