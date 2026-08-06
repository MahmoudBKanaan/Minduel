package com.minduel.battle.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.minduel.battle.domain.BattleResult;
import com.minduel.battle.domain.FairnessResponse;
import com.minduel.battle.domain.PeerScore;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import javax.sql.DataSource;
import org.junit.jupiter.api.DisplayName;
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

/**
 * Ticket 1317: database concurrency tests proving unique peer score, fairness response and battle
 * result constraints under parallel commands (KB server-authority uniqueness).
 */
@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=validate")
@ContextConfiguration(classes = ScoringConstraintConcurrencyTest.PersistenceTestConfiguration.class)
@Import({PeerScoreRepositoryAdapter.class, FairnessResponseRepositoryAdapter.class, BattleResultRepositoryAdapter.class
})
@Testcontainers
@DisplayName("1317 scoring constraint concurrency")
class ScoringConstraintConcurrencyTest {
    private static final DockerImageName POSTGRES_18 = DockerImageName.parse(
                    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938")
            .asCompatibleSubstituteFor("postgres");

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer(POSTGRES_18)
            .withDatabaseName("minduel_scoring_concurrency")
            .withUsername("postgres")
            .withPassword("test-only");

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        BattleRepositoryMigrations.migrate(postgres);
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("spring.flyway.locations", ScoringConstraintConcurrencyTest::migrationLocations);
        registry.add("spring.flyway.enabled", () -> false);
    }

    @Autowired
    private PeerScoreRepositoryAdapter peerScores;

    @Autowired
    private FairnessResponseRepositoryAdapter fairnessResponses;

    @Autowired
    private BattleResultRepositoryAdapter battleResults;

    @Autowired
    private DataSource dataSource;

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void parallelPeerScoreCommandsAllowExactlyOnePerRoundScorer() throws Exception {
        RoundFixture fixture = insertRoundFixture();
        CountDownLatch start = new CountDownLatch(1);
        int workers = 8;
        AtomicInteger successes = new AtomicInteger();
        AtomicInteger conflicts = new AtomicInteger();
        try (var executor = Executors.newFixedThreadPool(workers)) {
            List<Future<?>> futures = new ArrayList<>(workers);
            for (int i = 0; i < workers; i++) {
                futures.add(executor.submit(() -> {
                    await(start);
                    try {
                        peerScores.submit(peerScore(fixture, UUID.randomUUID()));
                        successes.incrementAndGet();
                    } catch (DataIntegrityViolationException expected) {
                        conflicts.incrementAndGet();
                    }
                }));
            }
            start.countDown();
            for (Future<?> future : futures) {
                future.get();
            }
        }
        assertThat(successes.get()).isEqualTo(1);
        assertThat(conflicts.get()).isEqualTo(workers - 1);
        assertThat(peerScores.findByRoundAndScorer(fixture.battleId(), fixture.roundId(), fixture.scorerId()))
                .isPresent();
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void parallelFairnessCommandsAllowExactlyOneResponsePerPeerScore() throws Exception {
        RoundFixture fixture = insertRoundFixture();
        PeerScore score = peerScores.submit(peerScore(fixture, UUID.randomUUID()));
        peerScores.reveal(score.id(), REVEALED);

        CountDownLatch start = new CountDownLatch(1);
        int workers = 8;
        AtomicInteger successes = new AtomicInteger();
        AtomicInteger conflicts = new AtomicInteger();
        try (var executor = Executors.newFixedThreadPool(workers)) {
            List<Future<?>> futures = new ArrayList<>(workers);
            for (int i = 0; i < workers; i++) {
                final boolean unfair = i % 2 == 0;
                futures.add(executor.submit(() -> {
                    await(start);
                    try {
                        fairnessResponses.record(new FairnessResponse(
                                UUID.randomUUID(),
                                score.id(),
                                fixture.recipientId(),
                                unfair ? "UNFAIR" : "FAIR",
                                UUID.randomUUID(),
                                SUBMITTED.plusSeconds(10),
                                unfair));
                        successes.incrementAndGet();
                    } catch (DataIntegrityViolationException expected) {
                        conflicts.incrementAndGet();
                    }
                }));
            }
            start.countDown();
            for (Future<?> future : futures) {
                future.get();
            }
        }
        assertThat(successes.get()).isEqualTo(1);
        assertThat(conflicts.get()).isEqualTo(workers - 1);
        assertThat(fairnessResponses.findByPeerScoreId(score.id())).isPresent();
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void parallelResultFinalisationCommandsAllowExactlyOneResultPerBattle() throws Exception {
        ResultFixture fixture = insertCompletedBattle();
        CountDownLatch start = new CountDownLatch(1);
        int workers = 8;
        AtomicInteger successes = new AtomicInteger();
        AtomicInteger conflicts = new AtomicInteger();
        try (var executor = Executors.newFixedThreadPool(workers)) {
            List<Future<?>> futures = new ArrayList<>(workers);
            for (int i = 0; i < workers; i++) {
                futures.add(executor.submit(() -> {
                    await(start);
                    try {
                        battleResults.finalizeResult(result(fixture));
                        successes.incrementAndGet();
                    } catch (DataIntegrityViolationException expected) {
                        conflicts.incrementAndGet();
                    }
                }));
            }
            start.countDown();
            for (Future<?> future : futures) {
                future.get();
            }
        }
        assertThat(successes.get()).isEqualTo(1);
        assertThat(conflicts.get()).isEqualTo(workers - 1);
        assertThat(battleResults.findByBattleId(fixture.battleId())).isPresent();
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void twoWayRacesAcrossPeerScoreFairnessAndResultEachKeepSingleWinner() throws Exception {
        // Peer score dual race
        RoundFixture scoreFixture = insertRoundFixture();
        CountDownLatch scoreStart = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            Future<Boolean> a = executor.submit(() -> submitScore(scoreStart, scoreFixture));
            Future<Boolean> b = executor.submit(() -> submitScore(scoreStart, scoreFixture));
            scoreStart.countDown();
            assertThat(Arrays.asList(a.get(), b.get())).containsExactlyInAnyOrder(true, false);
        }

        // Fairness dual race
        RoundFixture fairnessFixture = insertRoundFixture();
        PeerScore stored = peerScores.submit(peerScore(fairnessFixture, UUID.randomUUID()));
        peerScores.reveal(stored.id(), REVEALED);
        CountDownLatch fairnessStart = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            Future<Boolean> fair = executor.submit(
                    () -> recordFairness(fairnessStart, stored.id(), fairnessFixture.recipientId(), "FAIR", false));
            Future<Boolean> unfair = executor.submit(
                    () -> recordFairness(fairnessStart, stored.id(), fairnessFixture.recipientId(), "UNFAIR", true));
            fairnessStart.countDown();
            assertThat(Arrays.asList(fair.get(), unfair.get())).containsExactlyInAnyOrder(true, false);
        }

        // Result dual race
        ResultFixture resultFixture = insertCompletedBattle();
        CountDownLatch resultStart = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            Future<Boolean> first = executor.submit(() -> finalizeResult(resultStart, resultFixture));
            Future<Boolean> second = executor.submit(() -> finalizeResult(resultStart, resultFixture));
            resultStart.countDown();
            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
    }

    private boolean submitScore(CountDownLatch start, RoundFixture fixture) {
        await(start);
        try {
            peerScores.submit(peerScore(fixture, UUID.randomUUID()));
            return true;
        } catch (DataIntegrityViolationException expected) {
            return false;
        }
    }

    private boolean recordFairness(
            CountDownLatch start, UUID peerScoreId, UUID recipientId, String verdict, boolean strike) {
        await(start);
        try {
            fairnessResponses.record(new FairnessResponse(
                    UUID.randomUUID(),
                    peerScoreId,
                    recipientId,
                    verdict,
                    UUID.randomUUID(),
                    SUBMITTED.plusSeconds(10),
                    strike));
            return true;
        } catch (DataIntegrityViolationException expected) {
            return false;
        }
    }

    private boolean finalizeResult(CountDownLatch start, ResultFixture fixture) {
        await(start);
        try {
            battleResults.finalizeResult(result(fixture));
            return true;
        } catch (DataIntegrityViolationException expected) {
            return false;
        }
    }

    private static void await(CountDownLatch start) {
        try {
            start.await();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(ex);
        }
    }

    private static PeerScore peerScore(RoundFixture fixture, UUID commandId) {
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

    private static BattleResult result(ResultFixture fixture) {
        return new BattleResult(
                UUID.randomUUID(),
                fixture.battleId(),
                "ACCOUNT_A_WIN",
                FINALISED,
                "scoring-v1",
                (short) 80,
                (short) 70,
                (short) 0,
                (short) 0,
                (short) 0,
                (short) 0,
                (short) 80,
                (short) 70,
                fixture.accountA());
    }

    private RoundFixture insertRoundFixture() {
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
        return new RoundFixture(battle, round, turn, scorer, recipient);
    }

    private ResultFixture insertCompletedBattle() {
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
        return new ResultFixture(battle, accountA, accountB);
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
    private static final Instant FINALISED = Instant.parse("2026-07-18T14:00:00Z");

    private record RoundFixture(UUID battleId, UUID roundId, UUID answerTurnId, UUID scorerId, UUID recipientId) {}

    private record ResultFixture(UUID battleId, UUID accountA, UUID accountB) {}

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @EntityScan(basePackageClasses = {PeerScoreEntity.class, FairnessResponseEntity.class, BattleResultEntity.class})
    @EnableJpaRepositories(
            basePackageClasses = {
                SpringDataPeerScoreRepository.class,
                SpringDataFairnessResponseRepository.class,
                SpringDataBattleResultRepository.class
            })
    static class PersistenceTestConfiguration {}
}
