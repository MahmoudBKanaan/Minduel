package com.minduel.battle.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minduel.battle.domain.PeerScore;
import com.minduel.battle.domain.PeerScoreRepository;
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
@ContextConfiguration(classes = PeerScoreRepositoryTest.PersistenceTestConfiguration.class)
@Import(PeerScoreRepositoryAdapter.class)
@Testcontainers
class PeerScoreRepositoryTest {
    private static final DockerImageName POSTGRES_18 = DockerImageName.parse(
                    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938")
            .asCompatibleSubstituteFor("postgres");

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer(POSTGRES_18)
            .withDatabaseName("minduel_peer_score_repository")
            .withUsername("postgres")
            .withPassword("test-only");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        BattleRepositoryMigrations.migrate(postgres);
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("spring.flyway.locations", PeerScoreRepositoryTest::migrationLocations);
        registry.add("spring.flyway.enabled", () -> false);
    }

    @Autowired
    private PeerScoreRepositoryAdapter scores;

    @Autowired
    private DataSource dataSource;

    @Test
    void submitsAndQueriesOnlyDomainScores() {
        Fixture fixture = insertFixture();
        PeerScore score = score(fixture, UUID.randomUUID());
        scores.submit(score);
        assertThat(scores.findByClientCommandId(score.clientCommandId())).contains(score);
        assertThat(scores.findByRoundAndScorer(fixture.battleId(), fixture.roundId(), fixture.scorerId()))
                .contains(score);
        assertThat(scores.findRecipientScores(fixture.recipientId(), fixture.roundId()))
                .containsExactly(score);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void foreignKeysRangeParticipantsAndTimestampConstraintsAreEnforced() {
        Fixture fixture = insertFixture();
        assertInvalid(fixture, -1, fixture.scorerId(), fixture.recipientId(), SUBMITTED, LOCKED, null);
        assertInvalid(fixture, 11, fixture.scorerId(), fixture.recipientId(), SUBMITTED, LOCKED, null);
        assertInvalid(fixture, 5, fixture.scorerId(), fixture.scorerId(), SUBMITTED, LOCKED, null);
        assertInvalid(fixture, 5, fixture.scorerId(), fixture.recipientId(), LOCKED, SUBMITTED, null);
        assertInvalid(fixture, 5, fixture.scorerId(), fixture.recipientId(), SUBMITTED, LOCKED, SUBMITTED);
        Fixture invalidBattle = fixture.withBattleId(UUID.randomUUID());
        assertInvalid(invalidBattle, 5, fixture.scorerId(), fixture.recipientId(), SUBMITTED, LOCKED, null);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void duplicateScorerAndClientCommandAreForbidden() {
        Fixture fixture = insertFixture();
        UUID commandId = UUID.randomUUID();
        scores.submit(score(fixture, commandId));
        assertThatThrownBy(() -> scores.submit(score(fixture, UUID.randomUUID())))
                .isInstanceOf(DataIntegrityViolationException.class);
        Fixture another = insertFixture();
        assertThatThrownBy(() -> scores.submit(score(another, commandId)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentSubmissionAndRevealEachAllowOneWinner() throws Exception {
        Fixture fixture = insertFixture();
        CountDownLatch submitStart = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> submitAfter(submitStart, score(fixture, UUID.randomUUID())));
            var second = executor.submit(() -> submitAfter(submitStart, score(fixture, UUID.randomUUID())));
            submitStart.countDown();
            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
        PeerScore stored = scores.findByRoundAndScorer(fixture.battleId(), fixture.roundId(), fixture.scorerId())
                .orElseThrow();
        CountDownLatch revealStart = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> revealAfter(revealStart, stored.id()));
            var second = executor.submit(() -> revealAfter(revealStart, stored.id()));
            revealStart.countDown();
            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
        assertThat(scores.reveal(stored.id(), REVEALED.plusSeconds(1))).isFalse();
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void primaryQueriesHaveSupportingIndexes() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("SET enable_seqscan = off");
        assertThat(explain(
                        jdbc,
                        "WHERE battle_id='00000000-0000-0000-0000-000000000001' "
                                + "AND battle_round_id='00000000-0000-0000-0000-000000000002' "
                                + "AND scorer_participant_id='00000000-0000-0000-0000-000000000003'"))
                .contains("uq_peer_score_battle_round_scorer");
        assertThat(explain(
                        jdbc,
                        "WHERE recipient_participant_id='00000000-0000-0000-0000-000000000001' "
                                + "AND battle_round_id='00000000-0000-0000-0000-000000000002'"))
                .contains("idx_peer_score_recipient_round");
        assertThat(explain(jdbc, "WHERE client_command_id='00000000-0000-0000-0000-000000000001'"))
                .contains("uq_peer_score_client_command");
    }

    @Test
    void repositoryBoundaryExposesOnlyDomainOperations() {
        assertThat(PeerScoreRepository.class.getDeclaredMethods())
                .extracting(Method::getName)
                .containsExactlyInAnyOrder(
                        "submit", "findByClientCommandId", "findByRoundAndScorer", "findRecipientScores", "reveal");
        assertThat(PeerScoreRepository.class.getDeclaredMethods())
                .allSatisfy(method -> assertThat(method.getReturnType()).isNotEqualTo(PeerScoreEntity.class));
    }

    private boolean submitAfter(CountDownLatch start, PeerScore score) throws InterruptedException {
        start.await();
        try {
            scores.submit(score);
            return true;
        } catch (DataIntegrityViolationException expected) {
            return false;
        }
    }

    private boolean revealAfter(CountDownLatch start, UUID scoreId) throws InterruptedException {
        start.await();
        return scores.reveal(scoreId, REVEALED);
    }

    private void assertInvalid(
            Fixture fixture,
            int value,
            UUID scorerId,
            UUID recipientId,
            Instant submittedAt,
            Instant lockedAt,
            Instant revealedAt) {
        assertThatThrownBy(() -> new JdbcTemplate(dataSource)
                        .update(
                                """
                        INSERT INTO minduel.peer_score
                            (id,battle_id,battle_round_id,answer_turn_id,scorer_participant_id,
                             recipient_participant_id,score,client_command_id,submitted_at,locked_at,revealed_at)
                        VALUES (?,?,?,?,?,?,?,?,?,?,?)
                        """,
                                UUID.randomUUID(),
                                fixture.battleId(),
                                fixture.roundId(),
                                fixture.answerTurnId(),
                                scorerId,
                                recipientId,
                                value,
                                UUID.randomUUID(),
                                BattleRepositoryMigrations.timestamp(submittedAt),
                                BattleRepositoryMigrations.timestamp(lockedAt),
                                BattleRepositoryMigrations.timestamp(revealedAt)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private Fixture insertFixture() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        UUID accountA = first.toString().compareTo(second.toString()) < 0 ? first : second;
        UUID accountB = accountA.equals(first) ? second : first;
        UUID reservation = UUID.randomUUID();
        UUID battle = UUID.randomUUID();
        UUID scorer = UUID.randomUUID();
        UUID recipient = UUID.randomUUID();
        UUID question = UUID.randomUUID();
        UUID questionVersion = UUID.randomUUID();
        UUID round = UUID.randomUUID();
        UUID turn = UUID.randomUUID();
        jdbc.update("INSERT INTO minduel.account (id,status) VALUES (?,'ACTIVE'),(?,'ACTIVE')", accountA, accountB);
        jdbc.update("INSERT INTO minduel.question (id,stable_key) VALUES (?,?)", question, "question-" + question);
        jdbc.update("""
                INSERT INTO minduel.question_version
                    (id,question_id,version,language,lifecycle,difficulty,safety_class,
                     scoring_guidance,source_ref,licence_ref,content_hash,author_id)
                VALUES (?,?,1,'en','DRAFT','MEDIUM','STANDARD','guidance','source','licence',?,?)
                """, questionVersion, question, "a".repeat(64), accountA);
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
                java.sql.Timestamp.from(SUBMITTED.minusSeconds(300)),
                java.sql.Timestamp.from(SUBMITTED.plusSeconds(300)));
        jdbc.update("""
                INSERT INTO minduel.battle
                    (id,match_reservation_id,language,state,current_round,sequence,version,
                     battle_rule_version,scoring_rule_version,progression_rule_version,created_at)
                VALUES (?,?,'en','ACTIVE',1,0,0,'battle-v1','scoring-v1','progression-v1',?)
                """, battle, reservation, java.sql.Timestamp.from(SUBMITTED.minusSeconds(60)));
        jdbc.update(
                """
                INSERT INTO minduel.battle_participant
                    (id,battle_id,account_id,seat,public_alias_snapshot,avatar_snapshot,connected,joined_at)
                VALUES (?,?,?,'A','Scorer',?,true,?),(?,?,?,'B','Recipient',?,true,?)
                """,
                scorer,
                battle,
                accountA,
                UUID.randomUUID(),
                java.sql.Timestamp.from(SUBMITTED.minusSeconds(30)),
                recipient,
                battle,
                accountB,
                UUID.randomUUID(),
                java.sql.Timestamp.from(SUBMITTED.minusSeconds(30)));
        jdbc.update("""
                INSERT INTO minduel.battle_round
                    (id,battle_id,round_number,question_version_id,first_speaker_seat,state,started_at)
                VALUES (?,?,1,?,'A','ANSWERING',?)
                """, round, battle, questionVersion, java.sql.Timestamp.from(SUBMITTED.minusSeconds(20)));
        jdbc.update(
                """
                INSERT INTO minduel.answer_turn
                    (id,battle_round_id,speaker_participant_id,ordinal,state,started_at,completed_at,timed_out)
                VALUES (?,?,?,1,'COMPLETED',?,?,false)
                """,
                turn,
                round,
                recipient,
                java.sql.Timestamp.from(SUBMITTED.minusSeconds(15)),
                java.sql.Timestamp.from(SUBMITTED.minusSeconds(1)));
        return new Fixture(battle, round, turn, scorer, recipient);
    }

    private static PeerScore score(Fixture fixture, UUID commandId) {
        return new PeerScore(
                UUID.randomUUID(),
                fixture.battleId(),
                fixture.roundId(),
                fixture.answerTurnId(),
                fixture.scorerId(),
                fixture.recipientId(),
                (short) 7,
                commandId,
                SUBMITTED,
                LOCKED,
                null);
    }

    private static String explain(JdbcTemplate jdbc, String predicate) {
        return String.join(
                "\n", jdbc.queryForList("EXPLAIN SELECT * FROM minduel.peer_score " + predicate, String.class));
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

    private static final Instant SUBMITTED = Instant.parse("2026-07-18T12:00:00Z");
    private static final Instant LOCKED = SUBMITTED.plusSeconds(1);
    private static final Instant REVEALED = LOCKED.plusSeconds(1);

    private record Fixture(UUID battleId, UUID roundId, UUID answerTurnId, UUID scorerId, UUID recipientId) {
        Fixture withBattleId(UUID replacement) {
            return new Fixture(replacement, roundId, answerTurnId, scorerId, recipientId);
        }
    }

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @EntityScan(basePackageClasses = PeerScoreEntity.class)
    @EnableJpaRepositories(basePackageClasses = SpringDataPeerScoreRepository.class)
    static class PersistenceTestConfiguration {}
}
