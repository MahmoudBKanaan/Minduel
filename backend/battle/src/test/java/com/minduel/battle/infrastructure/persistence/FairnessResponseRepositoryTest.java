package com.minduel.battle.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minduel.battle.domain.FairnessResponse;
import com.minduel.battle.domain.FairnessResponseRepository;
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
@ContextConfiguration(classes = FairnessResponseRepositoryTest.PersistenceTestConfiguration.class)
@Import(FairnessResponseRepositoryAdapter.class)
@Testcontainers
class FairnessResponseRepositoryTest {
    private static final DockerImageName POSTGRES_18 = DockerImageName.parse(
                    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938")
            .asCompatibleSubstituteFor("postgres");

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer(POSTGRES_18)
            .withDatabaseName("minduel_fairness_response_repository")
            .withUsername("postgres")
            .withPassword("test-only");

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        BattleRepositoryMigrations.migrate(postgres);
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("spring.flyway.locations", FairnessResponseRepositoryTest::migrationLocations);
        registry.add("spring.flyway.enabled", () -> false);
    }

    @Autowired
    private FairnessResponseRepositoryAdapter responses;

    @Autowired
    private DataSource dataSource;

    @Test
    void recordsAndQueriesDomainResponses() {
        Fixture fixture = insertFixture();
        FairnessResponse response = response(fixture, UUID.randomUUID(), "FAIR", false);
        responses.record(response);
        assertThat(responses.findByPeerScoreId(fixture.peerScoreId())).contains(response);
        assertThat(responses.findByClientCommandId(response.clientCommandId())).contains(response);
        assertThat(responses.findParticipantResponses(fixture.recipientId())).containsExactly(response);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void foreignKeysResponseAndStrikeConstraintsAreEnforced() {
        Fixture fixture = insertFixture();
        assertInvalid(UUID.randomUUID(), fixture.recipientId(), "FAIR", false);
        assertInvalid(fixture.peerScoreId(), UUID.randomUUID(), "FAIR", false);
        assertInvalid(fixture.peerScoreId(), fixture.recipientId(), "UNKNOWN", false);
        assertInvalid(fixture.peerScoreId(), fixture.recipientId(), "FAIR", true);
        assertInvalid(fixture.peerScoreId(), fixture.recipientId(), "NO_RESPONSE", true);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void peerScoreAndNonNullClientCommandAreUniqueWhileNullCommandsRemainAllowed() {
        Fixture first = insertFixture();
        UUID command = UUID.randomUUID();
        responses.record(response(first, command, "UNFAIR", true));
        assertThatThrownBy(() -> responses.record(response(first, UUID.randomUUID(), "FAIR", false)))
                .isInstanceOf(DataIntegrityViolationException.class);

        Fixture second = insertFixture();
        assertThatThrownBy(() -> responses.record(response(second, command, "FAIR", false)))
                .isInstanceOf(DataIntegrityViolationException.class);
        responses.record(response(insertFixture(), null, "NO_RESPONSE", false));
        responses.record(response(insertFixture(), null, "NO_RESPONSE", false));
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentFinalResponsesAllowExactlyOneWinner() throws Exception {
        Fixture fixture = insertFixture();
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var fair = executor.submit(() -> recordAfter(start, response(fixture, UUID.randomUUID(), "FAIR", false)));
            var unfair =
                    executor.submit(() -> recordAfter(start, response(fixture, UUID.randomUUID(), "UNFAIR", true)));
            start.countDown();
            assertThat(Arrays.asList(fair.get(), unfair.get())).containsExactlyInAnyOrder(true, false);
        }
        assertThat(responses.findByPeerScoreId(fixture.peerScoreId())).isPresent();
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void primaryQueriesHaveSupportingIndexes() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("SET enable_seqscan = off");
        assertThat(explain(jdbc, "WHERE peer_score_id='00000000-0000-0000-0000-000000000001'"))
                .contains("uq_fairness_response_peer_score");
        assertThat(explain(jdbc, "WHERE client_command_id='00000000-0000-0000-0000-000000000001'"))
                .contains("uq_fairness_response_client_command");
        assertThat(explain(
                        jdbc,
                        "WHERE recipient_participant_id='00000000-0000-0000-0000-000000000001' "
                                + "ORDER BY submitted_at DESC"))
                .contains("idx_fairness_response_recipient_submitted");
    }

    @Test
    void immutableRepositoryBoundaryExposesOnlyDomainOperations() {
        assertThat(FairnessResponseRepository.class.getDeclaredMethods())
                .extracting(Method::getName)
                .containsExactlyInAnyOrder(
                        "record", "findByPeerScoreId", "findByClientCommandId", "findParticipantResponses");
        assertThat(FairnessResponseRepository.class.getDeclaredMethods())
                .allSatisfy(method -> assertThat(method.getReturnType()).isNotEqualTo(FairnessResponseEntity.class));
    }

    private boolean recordAfter(CountDownLatch start, FairnessResponse response) throws InterruptedException {
        start.await();
        try {
            responses.record(response);
            return true;
        } catch (DataIntegrityViolationException expected) {
            return false;
        }
    }

    private void assertInvalid(UUID peerScoreId, UUID recipientId, String value, boolean strike) {
        assertThatThrownBy(() -> new JdbcTemplate(dataSource)
                        .update(
                                """
                        INSERT INTO minduel.fairness_response
                            (id,peer_score_id,recipient_participant_id,response,submitted_at,strike_generated)
                        VALUES (?,?,?,?,?,?)
                        """,
                                UUID.randomUUID(),
                                peerScoreId,
                                recipientId,
                                value,
                                java.sql.Timestamp.from(SUBMITTED),
                                strike))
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
        UUID peerScore = UUID.randomUUID();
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
                java.sql.Timestamp.from(SUBMITTED.minusSeconds(5)));
        jdbc.update(
                """
                INSERT INTO minduel.peer_score
                    (id,battle_id,battle_round_id,answer_turn_id,scorer_participant_id,
                     recipient_participant_id,score,client_command_id,submitted_at,locked_at,revealed_at)
                VALUES (?,?,?,?,?,?,7,?,?,?,?)
                """,
                peerScore,
                battle,
                round,
                turn,
                scorer,
                recipient,
                UUID.randomUUID(),
                java.sql.Timestamp.from(SUBMITTED.minusSeconds(4)),
                java.sql.Timestamp.from(SUBMITTED.minusSeconds(3)),
                java.sql.Timestamp.from(SUBMITTED.minusSeconds(2)));
        return new Fixture(peerScore, recipient);
    }

    private static FairnessResponse response(Fixture fixture, UUID commandId, String value, boolean strike) {
        return new FairnessResponse(
                UUID.randomUUID(), fixture.peerScoreId(), fixture.recipientId(), value, commandId, SUBMITTED, strike);
    }

    private static String explain(JdbcTemplate jdbc, String predicate) {
        return String.join(
                "\n", jdbc.queryForList("EXPLAIN SELECT * FROM minduel.fairness_response " + predicate, String.class));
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

    private record Fixture(UUID peerScoreId, UUID recipientId) {}

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @EntityScan(basePackageClasses = FairnessResponseEntity.class)
    @EnableJpaRepositories(basePackageClasses = SpringDataFairnessResponseRepository.class)
    static class PersistenceTestConfiguration {}
}
