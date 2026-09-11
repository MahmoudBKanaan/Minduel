package com.minduel.battle.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minduel.battle.domain.BattleParticipant;
import com.minduel.battle.domain.BattleParticipantRepository;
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
@ContextConfiguration(classes = BattleParticipantRepositoryTest.PersistenceTestConfiguration.class)
@Import(BattleParticipantRepositoryAdapter.class)
@Testcontainers
class BattleParticipantRepositoryTest {
    private static final DockerImageName POSTGRES_18 = DockerImageName.parse(
                    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938")
            .asCompatibleSubstituteFor("postgres");

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer(POSTGRES_18)
            .withDatabaseName("minduel_battle_participant_repository")
            .withUsername("postgres")
            .withPassword("test-only");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        BattleRepositoryMigrations.migrate(postgres);
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("spring.flyway.locations", BattleParticipantRepositoryTest::migrationLocations);
        registry.add("spring.flyway.enabled", () -> false);
    }

    @Autowired
    private BattleParticipantRepositoryAdapter participants;

    @Autowired
    private DataSource dataSource;

    @Test
    void assignsAndQueriesBattleParticipantsInSeatOrder() {
        Fixture fixture = insertBattle();
        BattleParticipant seatB = participant(fixture, fixture.accountB(), "B");
        BattleParticipant seatA = participant(fixture, fixture.accountA(), "A");

        participants.assignSeat(seatB);
        participants.assignSeat(seatA);

        assertThat(participants.findByBattleAndAccount(fixture.battleId(), fixture.accountA()))
                .contains(seatA);
        assertThat(participants.findBattleParticipants(fixture.battleId()))
                .extracting(BattleParticipant::seat)
                .containsExactly("A", "B");
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void foreignKeysSeatAliasAndDepartureConstraintsAreEnforced() {
        Fixture fixture = insertBattle();
        assertInvalid(UUID.randomUUID(), fixture.accountA(), "A", "Alias", JOINED, null);
        assertInvalid(fixture.battleId(), UUID.randomUUID(), "A", "Alias", JOINED, null);
        assertInvalid(fixture.battleId(), fixture.accountA(), "C", "Alias", JOINED, null);
        assertInvalid(fixture.battleId(), fixture.accountA(), "A", " ", JOINED, null);
        assertInvalid(fixture.battleId(), fixture.accountA(), "A", "Alias", JOINED, BEFORE_JOINED);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void duplicateSeatAndAccountAssignmentsAreForbidden() {
        Fixture fixture = insertBattle();
        participants.assignSeat(participant(fixture, fixture.accountA(), "A"));

        assertThatThrownBy(() -> participants.assignSeat(participant(fixture, fixture.accountB(), "A")))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> participants.assignSeat(participant(fixture, fixture.accountA(), "B")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentSeatClaimsAllowExactlyOneWinner() throws Exception {
        Fixture fixture = insertBattle();
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> assignAfter(start, participant(fixture, fixture.accountA(), "A")));
            var second = executor.submit(() -> assignAfter(start, participant(fixture, fixture.accountB(), "A")));
            start.countDown();
            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void conditionalConnectionUpdateRejectsStaleAndConcurrentWriters() throws Exception {
        Fixture fixture = insertBattle();
        BattleParticipant participant = participants.assignSeat(participant(fixture, fixture.accountA(), "A"));
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> connectAfter(start, participant.id()));
            var second = executor.submit(() -> connectAfter(start, participant.id()));
            start.countDown();
            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
        assertThat(participants.changeConnection(participant.id(), false, true)).isFalse();
        assertThat(participants.markLeft(participant.id(), true, LEFT)).isTrue();
        assertThat(participants.markLeft(participant.id(), true, LEFT.plusSeconds(1)))
                .isFalse();
        assertThat(participants.changeConnection(participant.id(), false, true)).isFalse();
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void primaryQueriesHaveSupportingIndexes() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("SET enable_seqscan = off");
        assertThat(explain(jdbc, "WHERE battle_id='00000000-0000-0000-0000-000000000001' ORDER BY seat"))
                .contains("uq_battle_participant_seat");
        assertThat(explain(
                        jdbc,
                        "WHERE account_id='00000000-0000-0000-0000-000000000001' "
                                + "AND battle_id='00000000-0000-0000-0000-000000000002'"))
                .containsAnyOf("idx_battle_participant_account_battle", "uq_battle_participant_account_seat");
    }

    @Test
    void repositoryBoundaryExposesOnlyDomainSpecificOperations() {
        assertThat(BattleParticipantRepository.class.getDeclaredMethods())
                .extracting(Method::getName)
                .containsExactlyInAnyOrder(
                        "assignSeat",
                        "findByBattleAndAccount",
                        "findBattleParticipants",
                        "changeConnection",
                        "markLeft");
        assertThat(BattleParticipantRepository.class.getDeclaredMethods())
                .allSatisfy(method -> assertThat(method.getReturnType()).isNotEqualTo(BattleParticipantEntity.class));
    }

    private boolean assignAfter(CountDownLatch start, BattleParticipant participant) throws InterruptedException {
        start.await();
        try {
            participants.assignSeat(participant);
            return true;
        } catch (DataIntegrityViolationException expected) {
            return false;
        }
    }

    private boolean connectAfter(CountDownLatch start, UUID participantId) throws InterruptedException {
        start.await();
        return participants.changeConnection(participantId, false, true);
    }

    private void assertInvalid(
            UUID battleId, UUID accountId, String seat, String alias, Instant joinedAt, Instant leftAt) {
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
                                BattleRepositoryMigrations.timestamp(joinedAt),
                                BattleRepositoryMigrations.timestamp(leftAt)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private Fixture insertBattle() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        UUID accountA = first.toString().compareTo(second.toString()) < 0 ? first : second;
        UUID accountB = accountA.equals(first) ? second : first;
        UUID reservationId = UUID.randomUUID();
        UUID battleId = UUID.randomUUID();
        jdbc.update("INSERT INTO minduel.account (id,status) VALUES (?,'ACTIVE'),(?,'ACTIVE')", accountA, accountB);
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
                java.sql.Timestamp.from(JOINED.minusSeconds(300)),
                java.sql.Timestamp.from(JOINED.plusSeconds(300)));
        jdbc.update("""
                INSERT INTO minduel.battle
                    (id,match_reservation_id,language,state,current_round,sequence,version,
                     battle_rule_version,scoring_rule_version,progression_rule_version,created_at)
                VALUES (?,?,'en','LOBBY',0,0,0,'battle-v1','scoring-v1','progression-v1',?)
                """, battleId, reservationId, java.sql.Timestamp.from(JOINED.minusSeconds(60)));
        return new Fixture(battleId, accountA, accountB);
    }

    private static BattleParticipant participant(Fixture fixture, UUID accountId, String seat) {
        return new BattleParticipant(
                UUID.randomUUID(),
                fixture.battleId(),
                accountId,
                seat,
                "PublicAlias" + seat,
                UUID.randomUUID(),
                false,
                JOINED,
                null);
    }

    private static String explain(JdbcTemplate jdbc, String predicate) {
        return String.join(
                "\n", jdbc.queryForList("EXPLAIN SELECT * FROM minduel.battle_participant " + predicate, String.class));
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

    private static final Instant JOINED = Instant.parse("2026-07-18T12:00:00Z");
    private static final Instant BEFORE_JOINED = JOINED.minusSeconds(1);
    private static final Instant LEFT = JOINED.plusSeconds(60);

    private record Fixture(UUID battleId, UUID accountA, UUID accountB) {}

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @EntityScan(basePackageClasses = BattleParticipantEntity.class)
    @EnableJpaRepositories(basePackageClasses = SpringDataBattleParticipantRepository.class)
    static class PersistenceTestConfiguration {}
}
