package com.minduel.battle.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minduel.battle.domain.AnswerTurn;
import com.minduel.battle.domain.AnswerTurnRepository;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Timestamp;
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
@ContextConfiguration(classes = AnswerTurnRepositoryTest.PersistenceTestConfiguration.class)
@Import(AnswerTurnRepositoryAdapter.class)
@Testcontainers
class AnswerTurnRepositoryTest {
    private static final DockerImageName POSTGRES_18 = DockerImageName.parse(
                    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938")
            .asCompatibleSubstituteFor("postgres");

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer(POSTGRES_18)
            .withDatabaseName("minduel_answer_turn_repository")
            .withUsername("postgres")
            .withPassword("test-only");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        BattleRepositoryMigrations.migrate(postgres);
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("spring.flyway.locations", AnswerTurnRepositoryTest::migrationLocations);
        registry.add("spring.flyway.enabled", () -> false);
    }

    @Autowired
    private AnswerTurnRepositoryAdapter turns;

    @Autowired
    private DataSource dataSource;

    @Test
    void createsAndQueriesTurnsInOrdinalOrder() {
        Fixture fixture = insertFixture();
        AnswerTurn second = turn(fixture, (short) 2);
        AnswerTurn first = turn(fixture, (short) 1);
        turns.create(second);
        turns.create(first);

        assertThat(turns.findByRoundAndOrdinal(fixture.roundId(), (short) 1)).contains(first);
        assertThat(turns.findRoundTurns(fixture.roundId()))
                .extracting(AnswerTurn::ordinal)
                .containsExactly((short) 1, (short) 2);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void foreignKeysOrdinalStateAndLifecycleConstraintsAreEnforced() {
        Fixture fixture = insertFixture();
        assertInvalid(UUID.randomUUID(), fixture.participantId(), 1, "PENDING", null, null, false);
        assertInvalid(fixture.roundId(), UUID.randomUUID(), 1, "PENDING", null, null, false);
        assertInvalid(fixture.roundId(), fixture.participantId(), 0, "PENDING", null, null, false);
        assertInvalid(fixture.roundId(), fixture.participantId(), 3, "PENDING", null, null, false);
        assertInvalid(fixture.roundId(), fixture.participantId(), 1, "UNKNOWN", null, null, false);
        assertInvalid(fixture.roundId(), fixture.participantId(), 1, "STARTED", null, null, false);
        assertInvalid(fixture.roundId(), fixture.participantId(), 1, "COMPLETED", STARTED, null, false);
        assertInvalid(fixture.roundId(), fixture.participantId(), 1, "TIMED_OUT", STARTED, COMPLETED, false);
        assertInvalid(
                fixture.roundId(), fixture.participantId(), 1, "COMPLETED", STARTED, STARTED.minusSeconds(1), false);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void duplicateAndConcurrentOrdinalClaimsAreForbidden() throws Exception {
        Fixture fixture = insertFixture();
        turns.create(turn(fixture, (short) 1));
        assertThatThrownBy(() -> turns.create(turn(fixture, (short) 1)))
                .isInstanceOf(DataIntegrityViolationException.class);

        Fixture concurrentFixture = insertFixture();
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> createAfter(start, turn(concurrentFixture, (short) 1)));
            var second = executor.submit(() -> createAfter(start, turn(concurrentFixture, (short) 1)));
            start.countDown();
            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void expectedStateTransitionAllowsOneConcurrentWriterAndRejectsStaleState() throws Exception {
        Fixture fixture = insertFixture();
        AnswerTurn created = turns.create(turn(fixture, (short) 1));
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> transitionAfter(start, created.id(), "STARTED"));
            var second = executor.submit(() -> transitionAfter(start, created.id(), "TIMED_OUT"));
            start.countDown();
            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
        assertThat(turns.transition(created.id(), "PENDING", "STARTED", STARTED, null, false))
                .isFalse();
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void primaryQueriesUseSupportingIndexes() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("SET enable_seqscan = off");
        assertThat(explain(jdbc, "WHERE battle_round_id='00000000-0000-0000-0000-000000000001' " + "AND ordinal=1"))
                .contains("uq_answer_turn_round_ordinal");
        assertThat(explain(
                        jdbc,
                        "WHERE speaker_participant_id='00000000-0000-0000-0000-000000000001' " + "AND state='PENDING'"))
                .contains("idx_answer_turn_speaker_state");
    }

    @Test
    void repositoryBoundaryExposesOnlyDomainOperations() {
        assertThat(AnswerTurnRepository.class.getDeclaredMethods())
                .extracting(Method::getName)
                .containsExactlyInAnyOrder("create", "findByRoundAndOrdinal", "findRoundTurns", "transition");
        assertThat(AnswerTurnRepository.class.getDeclaredMethods())
                .allSatisfy(method -> assertThat(method.getReturnType()).isNotEqualTo(AnswerTurnEntity.class));
    }

    private boolean createAfter(CountDownLatch start, AnswerTurn turn) throws InterruptedException {
        start.await();
        try {
            turns.create(turn);
            return true;
        } catch (DataIntegrityViolationException expected) {
            return false;
        }
    }

    private boolean transitionAfter(CountDownLatch start, UUID id, String nextState) throws InterruptedException {
        start.await();
        boolean timedOut = nextState.equals("TIMED_OUT");
        return turns.transition(id, "PENDING", nextState, STARTED, timedOut ? COMPLETED : null, timedOut);
    }

    private void assertInvalid(
            UUID roundId,
            UUID participantId,
            int ordinal,
            String state,
            Instant startedAt,
            Instant completedAt,
            boolean timedOut) {
        assertThatThrownBy(() -> new JdbcTemplate(dataSource)
                        .update(
                                """
                        INSERT INTO minduel.answer_turn
                            (id,battle_round_id,speaker_participant_id,ordinal,state,
                             started_at,completed_at,timed_out)
                        VALUES (?,?,?,?,?,?,?,?)
                        """,
                                UUID.randomUUID(),
                                roundId,
                                participantId,
                                ordinal,
                                state,
                                timestamp(startedAt),
                                timestamp(completedAt),
                                timedOut))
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
        UUID participantId = UUID.randomUUID();
        UUID questionId = UUID.randomUUID();
        UUID questionVersionId = UUID.randomUUID();
        UUID roundId = UUID.randomUUID();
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
                timestamp(STARTED.minusSeconds(300)),
                timestamp(STARTED.plusSeconds(300)));
        jdbc.update("""
                INSERT INTO minduel.battle
                    (id,match_reservation_id,language,state,current_round,sequence,version,
                     battle_rule_version,scoring_rule_version,progression_rule_version,created_at)
                VALUES (?,?,'en','ACTIVE',1,0,0,'battle-v1','scoring-v1','progression-v1',?)
                """, battleId, reservationId, timestamp(STARTED.minusSeconds(60)));
        jdbc.update("""
                INSERT INTO minduel.battle_participant
                    (id,battle_id,account_id,seat,public_alias_snapshot,avatar_snapshot,connected,joined_at)
                VALUES (?,?,?,'A','Alias',?,true,?)
                """, participantId, battleId, accountA, UUID.randomUUID(), timestamp(STARTED.minusSeconds(30)));
        jdbc.update("""
                INSERT INTO minduel.battle_round
                    (id,battle_id,round_number,question_version_id,first_speaker_seat,state)
                VALUES (?,?,1,?,'A','PENDING')
                """, roundId, battleId, questionVersionId);
        return new Fixture(roundId, participantId);
    }

    private static AnswerTurn turn(Fixture fixture, short ordinal) {
        return new AnswerTurn(
                UUID.randomUUID(), fixture.roundId(), fixture.participantId(), ordinal, "PENDING", null, null, false);
    }

    private static Timestamp timestamp(Instant value) {
        return value == null ? null : Timestamp.from(value);
    }

    private static String explain(JdbcTemplate jdbc, String predicate) {
        return String.join(
                "\n", jdbc.queryForList("EXPLAIN SELECT * FROM minduel.answer_turn " + predicate, String.class));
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
    private static final Instant COMPLETED = STARTED.plusSeconds(60);

    private record Fixture(UUID roundId, UUID participantId) {}

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @EntityScan(basePackageClasses = AnswerTurnEntity.class)
    @EnableJpaRepositories(basePackageClasses = SpringDataAnswerTurnRepository.class)
    static class PersistenceTestConfiguration {}
}
