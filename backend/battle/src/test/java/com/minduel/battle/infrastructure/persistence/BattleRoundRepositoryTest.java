package com.minduel.battle.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minduel.battle.domain.BattleRound;
import com.minduel.battle.domain.BattleRoundRepository;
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
@ContextConfiguration(classes = BattleRoundRepositoryTest.PersistenceTestConfiguration.class)
@Import(BattleRoundRepositoryAdapter.class)
@Testcontainers
class BattleRoundRepositoryTest {
    private static final DockerImageName POSTGRES_18 = DockerImageName.parse(
                    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938")
            .asCompatibleSubstituteFor("postgres");

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer(POSTGRES_18)
            .withDatabaseName("minduel_battle_round_repository")
            .withUsername("postgres")
            .withPassword("test-only");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        BattleRepositoryMigrations.migrate(postgres);
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("spring.flyway.locations", BattleRoundRepositoryTest::migrationLocations);
        registry.add("spring.flyway.enabled", () -> false);
    }

    @Autowired
    private BattleRoundRepositoryAdapter rounds;

    @Autowired
    private DataSource dataSource;

    @Test
    void createsAndQueriesRoundsInNumberOrder() {
        Fixture fixture = insertFixture();
        BattleRound second = round(fixture, 2);
        BattleRound first = round(fixture, 1);
        rounds.create(second);
        rounds.create(first);

        assertThat(rounds.findByBattleAndRoundNumber(fixture.battleId(), 1)).contains(first);
        assertThat(rounds.findBattleRounds(fixture.battleId()))
                .extracting(BattleRound::roundNumber)
                .containsExactly(1, 2);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void foreignKeysRoundSeatStateAndTimestampConstraintsAreEnforced() {
        Fixture fixture = insertFixture();
        assertInvalid(UUID.randomUUID(), fixture.questionVersionId(), 1, "A", "PENDING", null, null);
        assertInvalid(fixture.battleId(), UUID.randomUUID(), 1, "A", "PENDING", null, null);
        assertInvalid(fixture.battleId(), fixture.questionVersionId(), 0, "A", "PENDING", null, null);
        assertInvalid(fixture.battleId(), fixture.questionVersionId(), 11, "A", "PENDING", null, null);
        assertInvalid(fixture.battleId(), fixture.questionVersionId(), 1, "C", "PENDING", null, null);
        assertInvalid(fixture.battleId(), fixture.questionVersionId(), 1, "A", "UNKNOWN", null, null);
        assertInvalid(fixture.battleId(), fixture.questionVersionId(), 1, "A", "COMPLETED", null, COMPLETED);
        assertInvalid(
                fixture.battleId(), fixture.questionVersionId(), 1, "A", "COMPLETED", STARTED, STARTED.minusSeconds(1));
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void duplicateRoundNumberIsForbidden() {
        Fixture fixture = insertFixture();
        rounds.create(round(fixture, 1));
        assertThatThrownBy(() -> rounds.create(round(fixture, 1))).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentRoundCreationAllowsExactlyOneWinner() throws Exception {
        Fixture fixture = insertFixture();
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> createAfter(start, round(fixture, 1)));
            var second = executor.submit(() -> createAfter(start, round(fixture, 1)));
            start.countDown();
            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void expectedStateTransitionRejectsStaleAndConcurrentWriters() throws Exception {
        Fixture fixture = insertFixture();
        BattleRound created = rounds.create(round(fixture, 1));
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> transitionAfter(start, created.id(), "ANSWERING"));
            var second = executor.submit(() -> transitionAfter(start, created.id(), "TERMINATED"));
            start.countDown();
            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
        assertThat(rounds.transition(
                        created.id(), "PENDING", "ANSWERING", STARTED, null, ANSWER_DEADLINE, null, null, null, null))
                .isFalse();
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void primaryQueriesHaveSupportingIndexes() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("SET enable_seqscan = off");
        assertThat(explain(jdbc, "WHERE battle_id='00000000-0000-0000-0000-000000000001' " + "AND round_number=1"))
                .contains("uq_battle_round_number");
        assertThat(explain(
                        jdbc,
                        "WHERE battle_id='00000000-0000-0000-0000-000000000001' "
                                + "AND state='PENDING' ORDER BY round_number"))
                .contains("idx_battle_round_battle_state");
        assertThat(explain(jdbc, "WHERE question_version_id='00000000-0000-0000-0000-000000000001'"))
                .contains("idx_battle_round_question_version");
    }

    @Test
    void repositoryBoundaryExposesOnlyDomainOperations() {
        assertThat(BattleRoundRepository.class.getDeclaredMethods())
                .extracting(Method::getName)
                .containsExactlyInAnyOrder("create", "findByBattleAndRoundNumber", "findBattleRounds", "transition");
        assertThat(BattleRoundRepository.class.getDeclaredMethods())
                .allSatisfy(method -> assertThat(method.getReturnType()).isNotEqualTo(BattleRoundEntity.class));
    }

    private boolean createAfter(CountDownLatch start, BattleRound round) throws InterruptedException {
        start.await();
        try {
            rounds.create(round);
            return true;
        } catch (DataIntegrityViolationException expected) {
            return false;
        }
    }

    private boolean transitionAfter(CountDownLatch start, UUID roundId, String nextState) throws InterruptedException {
        start.await();
        return rounds.transition(roundId, "PENDING", nextState, STARTED, null, ANSWER_DEADLINE, null, null, null, null);
    }

    private void assertInvalid(
            UUID battleId,
            UUID questionVersionId,
            int number,
            String seat,
            String state,
            Instant startedAt,
            Instant completedAt) {
        assertThatThrownBy(() -> new JdbcTemplate(dataSource)
                        .update(
                                """
                        INSERT INTO minduel.battle_round
                            (id,battle_id,round_number,question_version_id,first_speaker_seat,
                             state,started_at,completed_at)
                        VALUES (?,?,?,?,?,?,?,?)
                        """,
                                UUID.randomUUID(),
                                battleId,
                                number,
                                questionVersionId,
                                seat,
                                state,
                                BattleRepositoryMigrations.timestamp(startedAt),
                                BattleRepositoryMigrations.timestamp(completedAt)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private Fixture insertFixture() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        UUID accountA = first.toString().compareTo(second.toString()) < 0 ? first : second;
        UUID accountB = accountA.equals(first) ? second : first;
        UUID reservationId = UUID.randomUUID();
        UUID battleId = UUID.randomUUID();
        UUID questionId = UUID.randomUUID();
        UUID questionVersionId = UUID.randomUUID();
        jdbc.update("INSERT INTO minduel.account (id,status) VALUES (?,'ACTIVE'),(?,'ACTIVE')", accountA, accountB);
        jdbc.update("INSERT INTO minduel.question (id,stable_key) VALUES (?,?)", questionId, "question-" + questionId);
        jdbc.update("""
                INSERT INTO minduel.question_version
                    (id,question_id,version,language,lifecycle,difficulty,safety_class,
                     scoring_guidance,source_ref,licence_ref,content_hash,author_id)
                VALUES (?,?,1,'en','DRAFT','MEDIUM','STANDARD','guidance','source','licence',?,?)
                """, questionVersionId, questionId, "a".repeat(64), accountA);
        jdbc.update(
                """
                INSERT INTO minduel.match_reservation
                    (id,account_a_id,account_b_id,mode,language,algorithm_version,
                     score_components,lease_version,reserved_at,expires_at,state)
                VALUES (?,?,?,'RANDOM','en','matching-v1','{}',0,?,?,'ACCEPTED')
                """,
                reservationId,
                accountA,
                accountB,
                java.sql.Timestamp.from(STARTED.minusSeconds(300)),
                java.sql.Timestamp.from(STARTED.plusSeconds(300)));
        jdbc.update("""
                INSERT INTO minduel.battle
                    (id,match_reservation_id,language,state,current_round,sequence,version,
                     battle_rule_version,scoring_rule_version,progression_rule_version,created_at)
                VALUES (?,?,'en','ACTIVE',0,0,0,'battle-v1','scoring-v1','progression-v1',?)
                """, battleId, reservationId, java.sql.Timestamp.from(STARTED.minusSeconds(60)));
        return new Fixture(battleId, questionVersionId);
    }

    private static BattleRound round(Fixture fixture, int number) {
        return new BattleRound(
                UUID.randomUUID(),
                fixture.battleId(),
                number,
                fixture.questionVersionId(),
                number % 2 == 0 ? "B" : "A",
                "PENDING",
                null,
                null,
                null,
                null,
                null,
                null,
                null);
    }

    private static String explain(JdbcTemplate jdbc, String predicate) {
        return String.join(
                "\n", jdbc.queryForList("EXPLAIN SELECT * FROM minduel.battle_round " + predicate, String.class));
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

    private static final Instant STARTED = Instant.parse("2026-07-18T12:00:00Z");
    private static final Instant COMPLETED = STARTED.plusSeconds(300);
    private static final Instant ANSWER_DEADLINE = STARTED.plusSeconds(60);

    private record Fixture(UUID battleId, UUID questionVersionId) {}

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @EntityScan(basePackageClasses = BattleRoundEntity.class)
    @EnableJpaRepositories(basePackageClasses = SpringDataBattleRoundRepository.class)
    static class PersistenceTestConfiguration {}
}
