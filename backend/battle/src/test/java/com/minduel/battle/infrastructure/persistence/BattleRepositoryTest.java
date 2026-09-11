package com.minduel.battle.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minduel.battle.domain.Battle;
import com.minduel.battle.domain.BattleRepository;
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
@ContextConfiguration(classes = BattleRepositoryTest.PersistenceTestConfiguration.class)
@Import(BattleRepositoryAdapter.class)
@Testcontainers
class BattleRepositoryTest {
    private static final DockerImageName POSTGRES_18 = DockerImageName.parse(
                    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938")
            .asCompatibleSubstituteFor("postgres");

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer(POSTGRES_18)
            .withDatabaseName("minduel_battle_repository")
            .withUsername("postgres")
            .withPassword("test-only");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        BattleRepositoryMigrations.migrate(postgres);
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("spring.flyway.locations", BattleRepositoryTest::migrationLocations);
        registry.add("spring.flyway.enabled", () -> false);
    }

    @Autowired
    private BattleRepositoryAdapter battles;

    @Autowired
    private DataSource dataSource;

    @Test
    void createsAndFindsBattleByIdentityAndReservation() {
        Reservation reservation = insertReservation();
        Battle created = battles.create(battle(reservation.id(), UUID.randomUUID()));
        assertThat(battles.findById(created.id())).contains(created);
        assertThat(battles.findByMatchReservation(reservation.id())).contains(created);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void foreignKeyRoundSequenceStateRuleAndFinalTimestampConstraintsAreEnforced() {
        Reservation reservation = insertReservation();
        assertInvalid(UUID.randomUUID(), 0, 0, "LOBBY", "battle-v1", null);
        assertInvalid(reservation.id(), -1, 0, "LOBBY", "battle-v1", null);
        assertInvalid(reservation.id(), 11, 0, "LOBBY", "battle-v1", null);
        assertInvalid(reservation.id(), 0, -1, "LOBBY", "battle-v1", null);
        assertInvalid(reservation.id(), 0, 0, "UNKNOWN", "battle-v1", null);
        assertInvalid(reservation.id(), 0, 0, "LOBBY", " ", null);
        assertInvalid(reservation.id(), 10, 10, "COMPLETED", "battle-v1", null);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void duplicateAndConcurrentBattleForReservationPermitsExactlyOneWinner() throws Exception {
        Reservation existing = insertReservation();
        battles.create(battle(existing.id(), UUID.randomUUID()));
        assertThatThrownBy(() -> battles.create(battle(existing.id(), UUID.randomUUID())))
                .isInstanceOf(DataIntegrityViolationException.class);

        Reservation concurrent = insertReservation();
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> attemptCreate(start, concurrent.id()));
            var second = executor.submit(() -> attemptCreate(start, concurrent.id()));
            start.countDown();
            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void expectedVersionSequenceAndStatePermitExactlyOneTransitionWinner() throws Exception {
        Reservation reservation = insertReservation();
        Battle battle = battles.create(battle(reservation.id(), UUID.randomUUID()));
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> transitionAfter(start, battle));
            var second = executor.submit(() -> transitionAfter(start, battle));
            start.countDown();
            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
        Battle active = battles.findById(battle.id()).orElseThrow();
        assertThat(active.state()).isEqualTo("ACTIVE");
        assertThat(active.sequence()).isEqualTo(1);
        assertThat(active.version()).isEqualTo(1);
        assertThat(battles.transition(battle.id(), 0, 0, "LOBBY", "SCORING", 1, 2, active.startedAt(), null, null))
                .isFalse();
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void finalisationLocksAllRuleVersionReferences() {
        Reservation reservation = insertReservation();
        Battle battle = battles.create(battle(reservation.id(), UUID.randomUUID()));
        Instant completedAt = Instant.parse("2026-07-18T12:10:00Z");
        assertThat(battles.transition(
                        battle.id(),
                        0,
                        0,
                        "LOBBY",
                        "COMPLETED",
                        10,
                        1,
                        Instant.parse("2026-07-18T12:01:00Z"),
                        completedAt,
                        null))
                .isTrue();
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        assertThatThrownBy(() -> jdbc.update(
                        "UPDATE minduel.battle SET scoring_rule_version='scoring-v2' WHERE id=?", battle.id()))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThat(jdbc.queryForObject(
                        "SELECT scoring_rule_version FROM minduel.battle WHERE id=?", String.class, battle.id()))
                .isEqualTo("scoring-v1");
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void participantForeignKeysSeatAliasAndUniquenessConstraintsAreEnforced() {
        Reservation reservation = insertReservation();
        Battle battle = battles.create(battle(reservation.id(), UUID.randomUUID()));
        insertParticipant(battle.id(), reservation.accountA(), "A", "Alias A");
        assertParticipantInvalid(battle.id(), reservation.accountB(), "A", "Alias B", "12:01:00Z", null);
        assertParticipantInvalid(battle.id(), reservation.accountA(), "B", "Alias A", "12:01:00Z", null);
        assertParticipantInvalid(battle.id(), reservation.accountB(), "C", "Alias B", "12:01:00Z", null);
        assertParticipantInvalid(battle.id(), reservation.accountB(), "B", " ", "12:01:00Z", null);
        assertParticipantInvalid(battle.id(), reservation.accountB(), "B", "Alias B", "12:02:00Z", "12:01:00Z");
        assertParticipantInvalid(UUID.randomUUID(), reservation.accountB(), "B", "Alias B", "12:01:00Z", null);
    }

    @Test
    void primaryQueriesUseReservationAndStateIndexes() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("SET enable_seqscan = off");
        assertThat(explain(jdbc, "WHERE match_reservation_id='00000000-0000-0000-0000-000000000001'::uuid"))
                .contains("uq_battle_match_reservation");
        assertThat(explain(jdbc, "WHERE state='ACTIVE' ORDER BY created_at DESC"))
                .contains("idx_battle_state_created");
    }

    @Test
    void repositoryExposesAggregateCommandsInsteadOfGenericMutation() {
        assertThat(Arrays.stream(BattleRepository.class.getMethods()).map(Method::getName))
                .contains("create", "findById", "findByMatchReservation", "transition")
                .doesNotContain("update", "save", "delete", "findAll");
    }

    private boolean attemptCreate(CountDownLatch start, UUID reservationId) throws InterruptedException {
        start.await();
        try {
            battles.create(battle(reservationId, UUID.randomUUID()));
            return true;
        } catch (DataIntegrityViolationException expected) {
            return false;
        }
    }

    private boolean transitionAfter(CountDownLatch start, Battle battle) throws InterruptedException {
        start.await();
        return battles.transition(
                battle.id(), 0, 0, "LOBBY", "ACTIVE", 1, 1, Instant.parse("2026-07-18T12:01:00Z"), null, null);
    }

    private void assertInvalid(
            UUID reservationId, int round, long sequence, String state, String battleRule, Instant completedAt) {
        assertThatThrownBy(() -> new JdbcTemplate(dataSource)
                        .update(
                                """
                        INSERT INTO minduel.battle
                            (id,match_reservation_id,language,state,current_round,sequence,version,
                             battle_rule_version,scoring_rule_version,progression_rule_version,
                             created_at,completed_at)
                        VALUES (?,?,'en',?,?,?,0,?,'scoring-v1','progression-v1',?,?)
                        """,
                                UUID.randomUUID(),
                                reservationId,
                                state,
                                round,
                                sequence,
                                battleRule,
                                BattleRepositoryMigrations.timestamp(Instant.parse("2026-07-18T12:00:00Z")),
                                BattleRepositoryMigrations.timestamp(completedAt)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private Reservation insertReservation() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        UUID accountA = first.toString().compareTo(second.toString()) < 0 ? first : second;
        UUID accountB = accountA.equals(first) ? second : first;
        UUID reservation = UUID.randomUUID();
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
                BattleRepositoryMigrations.timestamp(Instant.parse("2026-07-18T11:55:00Z")),
                BattleRepositoryMigrations.timestamp(Instant.parse("2026-07-18T12:05:00Z")));
        return new Reservation(reservation, accountA, accountB);
    }

    private void insertParticipant(UUID battleId, UUID accountId, String seat, String alias) {
        new JdbcTemplate(dataSource)
                .update(
                        """
                INSERT INTO minduel.battle_participant
                    (id,battle_id,account_id,seat,public_alias_snapshot,avatar_snapshot,connected,joined_at)
                VALUES (?,?,?,?,?,?,false,?)
                """,
                        UUID.randomUUID(),
                        battleId,
                        accountId,
                        seat,
                        alias,
                        UUID.randomUUID(),
                        BattleRepositoryMigrations.timestamp(Instant.parse("2026-07-18T12:01:00Z")));
    }

    private void assertParticipantInvalid(
            UUID battleId, UUID accountId, String seat, String alias, String joined, String left) {
        assertThatThrownBy(() -> new JdbcTemplate(dataSource)
                        .update(
                                """
                        INSERT INTO minduel.battle_participant
                            (id,battle_id,account_id,seat,public_alias_snapshot,avatar_snapshot,
                             connected,joined_at,left_at)
                        VALUES (?,?,?,?,?,?,false,?,?)
                        """,
                                UUID.randomUUID(),
                                battleId,
                                accountId,
                                seat,
                                alias,
                                UUID.randomUUID(),
                                BattleRepositoryMigrations.timestamp(Instant.parse("2026-07-18T" + joined)),
                                BattleRepositoryMigrations.timestamp(
                                        left == null ? null : Instant.parse("2026-07-18T" + left))))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private static Battle battle(UUID reservationId, UUID id) {
        return new Battle(
                id,
                reservationId,
                "en",
                null,
                "LOBBY",
                0,
                0,
                0,
                "battle-v1",
                "scoring-v1",
                "progression-v1",
                Instant.parse("2026-07-18T12:00:00Z"),
                null,
                null,
                null);
    }

    private static String explain(JdbcTemplate jdbc, String predicate) {
        return String.join("\n", jdbc.queryForList("EXPLAIN SELECT * FROM minduel.battle " + predicate, String.class));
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

    private record Reservation(UUID id, UUID accountA, UUID accountB) {}

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @EntityScan(basePackageClasses = BattleEntity.class)
    @EnableJpaRepositories(basePackageClasses = SpringDataBattleRepository.class)
    static class PersistenceTestConfiguration {}
}
