package com.minduel.battle.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minduel.battle.domain.BattleStateEvent;
import com.minduel.battle.domain.BattleStateEventRepository;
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
@ContextConfiguration(classes = BattleStateEventRepositoryTest.PersistenceTestConfiguration.class)
@Import(BattleStateEventRepositoryAdapter.class)
@Testcontainers
class BattleStateEventRepositoryTest {
    private static final DockerImageName POSTGRES_18 = DockerImageName.parse(
                    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938")
            .asCompatibleSubstituteFor("postgres");

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer(POSTGRES_18)
            .withDatabaseName("minduel_battle_state_event_repository")
            .withUsername("postgres")
            .withPassword("test-only");

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        BattleRepositoryMigrations.migrate(postgres);
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("spring.flyway.locations", BattleStateEventRepositoryTest::migrationLocations);
        registry.add("spring.flyway.enabled", () -> false);
    }

    @Autowired
    private BattleStateEventRepositoryAdapter events;

    @Autowired
    private DataSource dataSource;

    @Test
    void appendsFindsAndReplaysEventsInSequenceOrder() {
        UUID battleId = insertBattle();
        UUID correlationId = UUID.randomUUID();
        BattleStateEvent second = event(battleId, 2, correlationId, "{\"round\":2}");
        BattleStateEvent first = event(battleId, 1, correlationId, "{\"round\":1}");
        events.append(second);
        events.append(first);

        assertThat(events.findByBattleAndSequence(battleId, 1)).contains(first);
        assertThat(events.replayAfter(battleId, 0)).containsExactly(first, second);
        assertThat(events.findByCorrelationId(correlationId)).containsExactly(first, second);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void foreignKeySequenceTypeAndPayloadConstraintsAreEnforced() {
        UUID battleId = insertBattle();
        assertInvalid(UUID.randomUUID(), 1, "ROUND_STARTED", "{}");
        assertInvalid(battleId, -1, "ROUND_STARTED", "{}");
        assertInvalid(battleId, 1, " ", "{}");
        assertInvalid(battleId, 1, "ROUND_STARTED", "[]");
        assertInvalid(battleId, 1, "ROUND_STARTED", "{\"vector\":[1,2]}");
        assertInvalid(battleId, 1, "ROUND_STARTED", "{\"nested\":{\"strikeTotal\":2}}");
        assertInvalid(battleId, 1, "ROUND_STARTED", "{\"identity\":{\"email\":\"private@example.test\"}}");
        assertInvalid(battleId, 1, "ROUND_STARTED", "{\"report_notes\":\"private\"}");
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void duplicateAndConcurrentSequencesAreForbidden() throws Exception {
        UUID battleId = insertBattle();
        events.append(event(battleId, 1, UUID.randomUUID(), "{}"));
        assertThatThrownBy(() -> events.append(event(battleId, 1, UUID.randomUUID(), "{}")))
                .isInstanceOf(DataIntegrityViolationException.class);

        UUID concurrentBattle = insertBattle();
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(
                    () -> appendAfter(start, event(concurrentBattle, 1, UUID.randomUUID(), "{\"state\":\"ACTIVE\"}")));
            var second = executor.submit(() ->
                    appendAfter(start, event(concurrentBattle, 1, UUID.randomUUID(), "{\"state\":\"TERMINATED\"}")));
            start.countDown();
            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void persistedEventsRejectUpdatesAndDeletes() {
        UUID battleId = insertBattle();
        BattleStateEvent event = events.append(event(battleId, 1, UUID.randomUUID(), "{}"));
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        assertThatThrownBy(() -> jdbc.update(
                        "UPDATE minduel.battle_state_event SET event_type='CHANGED' WHERE id=?", event.id()))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("DELETE FROM minduel.battle_state_event WHERE id=?", event.id()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void primaryQueriesHaveSupportingIndexes() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("SET enable_seqscan = off");
        assertThat(explain(
                        jdbc,
                        "WHERE battle_id='00000000-0000-0000-0000-000000000001' " + "AND sequence>3 ORDER BY sequence"))
                .contains("uq_battle_state_event_sequence");
        assertThat(explain(jdbc, "WHERE correlation_id='00000000-0000-0000-0000-000000000001'"))
                .contains("idx_battle_state_event_correlation");
        assertThat(explain(
                        jdbc, "WHERE battle_id='00000000-0000-0000-0000-000000000001' " + "ORDER BY occurred_at DESC"))
                .contains("idx_battle_state_event_battle_occurred");
    }

    @Test
    void immutableRepositoryBoundaryExposesOnlyDomainOperations() {
        assertThat(BattleStateEventRepository.class.getDeclaredMethods())
                .extracting(Method::getName)
                .containsExactlyInAnyOrder("append", "findByBattleAndSequence", "replayAfter", "findByCorrelationId");
        assertThat(BattleStateEventRepository.class.getDeclaredMethods())
                .allSatisfy(method -> assertThat(method.getReturnType()).isNotEqualTo(BattleStateEventEntity.class));
    }

    private boolean appendAfter(CountDownLatch start, BattleStateEvent event) throws InterruptedException {
        start.await();
        try {
            events.append(event);
            return true;
        } catch (DataIntegrityViolationException expected) {
            return false;
        }
    }

    private void assertInvalid(UUID battleId, long sequence, String type, String payload) {
        assertThatThrownBy(() -> new JdbcTemplate(dataSource)
                        .update(
                                """
                        INSERT INTO minduel.battle_state_event
                            (id,battle_id,sequence,event_type,payload_json,occurred_at,correlation_id)
                        VALUES (?,?,?,?,?::jsonb,?,?)
                        """,
                                UUID.randomUUID(),
                                battleId,
                                sequence,
                                type,
                                payload,
                                java.sql.Timestamp.from(OCCURRED),
                                UUID.randomUUID()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private UUID insertBattle() {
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
                java.sql.Timestamp.from(OCCURRED.minusSeconds(300)),
                java.sql.Timestamp.from(OCCURRED.plusSeconds(300)));
        jdbc.update("""
                INSERT INTO minduel.battle
                    (id,match_reservation_id,language,state,current_round,sequence,version,
                     battle_rule_version,scoring_rule_version,progression_rule_version,created_at)
                VALUES (?,?,'en','ACTIVE',1,0,0,'battle-v1','scoring-v1','progression-v1',?)
                """, battle, reservation, java.sql.Timestamp.from(OCCURRED.minusSeconds(60)));
        return battle;
    }

    private static BattleStateEvent event(UUID battleId, long sequence, UUID correlationId, String payload) {
        return new BattleStateEvent(
                UUID.randomUUID(),
                battleId,
                sequence,
                "ROUND_STARTED",
                payload,
                OCCURRED.plusSeconds(sequence),
                correlationId);
    }

    private static String explain(JdbcTemplate jdbc, String predicate) {
        return String.join(
                "\n", jdbc.queryForList("EXPLAIN SELECT * FROM minduel.battle_state_event " + predicate, String.class));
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

    private static final Instant OCCURRED = Instant.parse("2026-07-18T12:00:00Z");

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @EntityScan(basePackageClasses = BattleStateEventEntity.class)
    @EnableJpaRepositories(basePackageClasses = SpringDataBattleStateEventRepository.class)
    static class PersistenceTestConfiguration {}
}
