package com.minduel.matchmaking.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minduel.matchmaking.domain.MatchReservation;
import com.minduel.matchmaking.domain.MatchReservationRepository;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Arrays;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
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
@ContextConfiguration(classes = MatchReservationRepositoryTest.PersistenceTestConfiguration.class)
@Import(MatchReservationRepositoryAdapter.class)
@Testcontainers
class MatchReservationRepositoryTest {
    private static final DockerImageName POSTGRES_18 = DockerImageName.parse(
                    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938")
            .asCompatibleSubstituteFor("postgres");

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer(POSTGRES_18)
            .withDatabaseName("minduel_match_reservation_repository")
            .withUsername("postgres")
            .withPassword("test-only");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        Flyway.configure()
                .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations(migrationLocations().split(","))
                .target("61")
                .load()
                .migrate();
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("spring.flyway.locations", MatchReservationRepositoryTest::migrationLocations);
        registry.add("spring.flyway.enabled", () -> false);
    }

    @Autowired
    private MatchReservationRepositoryAdapter reservations;

    @Autowired
    private DataSource dataSource;

    @Test
    void reservesFindsAndLocatesLeaseForEitherParticipant() {
        AccountPair pair = insertAccounts();
        MatchReservation created = reservations.reserve(reservation(pair, UUID.randomUUID(), "RESERVED"));
        Instant now = Instant.parse("2026-07-18T12:01:00Z");

        assertThat(reservations.findById(created.id())).contains(created);
        assertThat(reservations.findActiveForAccount(pair.accountAId(), now)).contains(created);
        assertThat(reservations.findActiveForAccount(pair.accountBId(), now)).contains(created);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void accountPairStateJsonLeaseAndExpiryConstraintsAreEnforced() {
        AccountPair pair = insertAccounts();
        assertInvalid(
                UUID.randomUUID(),
                pair.accountBId(),
                pair.accountBId(),
                "RANDOM",
                "en",
                "algorithm-v1",
                "{}",
                0,
                "RESERVED",
                "12:00:00Z",
                "12:05:00Z");
        assertInvalid(
                UUID.randomUUID(),
                pair.accountBId(),
                pair.accountAId(),
                "RANDOM",
                "en",
                "algorithm-v1",
                "{}",
                0,
                "RESERVED",
                "12:00:00Z",
                "12:05:00Z");
        assertInvalid(
                UUID.randomUUID(),
                pair.accountAId(),
                pair.accountBId(),
                "UNKNOWN",
                "en",
                "algorithm-v1",
                "{}",
                0,
                "RESERVED",
                "12:00:00Z",
                "12:05:00Z");
        assertInvalid(
                UUID.randomUUID(),
                pair.accountAId(),
                pair.accountBId(),
                "RANDOM",
                "fr",
                "algorithm-v1",
                "{}",
                0,
                "RESERVED",
                "12:00:00Z",
                "12:05:00Z");
        assertInvalid(
                UUID.randomUUID(),
                pair.accountAId(),
                pair.accountBId(),
                "RANDOM",
                "en",
                "algorithm-v1",
                "[]",
                0,
                "RESERVED",
                "12:00:00Z",
                "12:05:00Z");
        assertInvalid(
                UUID.randomUUID(),
                pair.accountAId(),
                pair.accountBId(),
                "RANDOM",
                "en",
                "algorithm-v1",
                "{}",
                -1,
                "RESERVED",
                "12:00:00Z",
                "12:05:00Z");
        assertInvalid(
                UUID.randomUUID(),
                pair.accountAId(),
                pair.accountBId(),
                "RANDOM",
                "en",
                "algorithm-v1",
                "{}",
                0,
                "UNKNOWN",
                "12:00:00Z",
                "12:05:00Z");
        assertInvalid(
                UUID.randomUUID(),
                pair.accountAId(),
                pair.accountBId(),
                "RANDOM",
                "en",
                "algorithm-v1",
                "{}",
                0,
                "RESERVED",
                "12:00:00Z",
                "12:00:00Z");
        assertInvalid(
                UUID.randomUUID(),
                UUID.randomUUID(),
                pair.accountBId(),
                "RANDOM",
                "en",
                "algorithm-v1",
                "{}",
                0,
                "RESERVED",
                "12:00:00Z",
                "12:05:00Z");
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void activePairIsUniqueButReleasedHistoryAllowsNewLease() {
        AccountPair pair = insertAccounts();
        reservations.reserve(reservation(pair, UUID.randomUUID(), "RESERVED"));
        assertThatThrownBy(() -> reservations.reserve(reservation(pair, UUID.randomUUID(), "RESERVED")))
                .isInstanceOf(DataIntegrityViolationException.class);
        new JdbcTemplate(dataSource)
                .update(
                        "UPDATE minduel.match_reservation SET state='RELEASED' WHERE account_a_id=? AND account_b_id=?",
                        pair.accountAId(),
                        pair.accountBId());
        assertThat(reservations.reserve(reservation(pair, UUID.randomUUID(), "RESERVED")))
                .isNotNull();
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentDuplicateActivePairPermitsExactlyOneWinner() throws Exception {
        AccountPair pair = insertAccounts();
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> attemptReserve(start, pair));
            var second = executor.submit(() -> attemptReserve(start, pair));
            start.countDown();
            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void expectedLeaseVersionAllowsOneDecisionWinnerAndSafeRetry() throws Exception {
        AccountPair pair = insertAccounts();
        MatchReservation lease = reservations.reserve(reservation(pair, UUID.randomUUID(), "RESERVED"));
        Instant decidedAt = Instant.parse("2026-07-18T12:01:00Z");
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> decideAfter(start, lease, pair.accountAId(), decidedAt));
            var second = executor.submit(() -> decideAfter(start, lease, pair.accountBId(), decidedAt));
            start.countDown();
            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
        MatchReservation afterFirst = reservations.findById(lease.id()).orElseThrow();
        UUID remaining = afterFirst.accountADecision() == null ? pair.accountAId() : pair.accountBId();
        assertThat(reservations.recordDecision(lease.id(), remaining, "ACCEPT", afterFirst.leaseVersion(), decidedAt))
                .isTrue();
        assertThat(reservations.findById(lease.id()).orElseThrow().state()).isEqualTo("ACCEPTED");
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void dueActiveLeasesExpireAndIncrementVersion() {
        AccountPair pair = insertAccounts();
        MatchReservation lease = reservations.reserve(reservation(pair, UUID.randomUUID(), "RESERVED"));
        assertThat(reservations.expireDue(Instant.parse("2026-07-18T12:06:00Z")))
                .isGreaterThanOrEqualTo(1);
        MatchReservation expired = reservations.findById(lease.id()).orElseThrow();
        assertThat(expired.state()).isEqualTo("EXPIRED");
        assertThat(expired.leaseVersion()).isEqualTo(1);
    }

    @Test
    void primaryQueriesUsePairParticipantAndExpiryIndexes() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("SET LOCAL enable_seqscan = off");
        assertThat(explain(
                        jdbc,
                        "WHERE account_a_id='00000000-0000-0000-0000-000000000001'::uuid "
                                + "AND account_b_id='00000000-0000-0000-0000-000000000002'::uuid "
                                + "AND state IN ('RESERVED','ACCEPTED')"))
                .containsAnyOf(
                        "uq_match_reservation_active_ordered_pair",
                        "idx_match_reservation_active_account_a",
                        "idx_match_reservation_active_account_b");
        assertThat(explain(
                        jdbc,
                        "WHERE account_a_id='00000000-0000-0000-0000-000000000001'::uuid "
                                + "AND state IN ('RESERVED','ACCEPTED') ORDER BY expires_at DESC"))
                .contains("idx_match_reservation_active_account_a");
        assertThat(explain(
                        jdbc,
                        "WHERE account_b_id='00000000-0000-0000-0000-000000000002'::uuid "
                                + "AND state IN ('RESERVED','ACCEPTED') ORDER BY expires_at DESC"))
                .contains("idx_match_reservation_active_account_b");
        assertThat(explain(jdbc, "WHERE state IN ('RESERVED','ACCEPTED') " + "AND expires_at <= CURRENT_TIMESTAMP"))
                .contains("idx_match_reservation_active_expiry");
    }

    @Test
    void repositoryExposesLeaseCommandsInsteadOfGenericMutation() {
        assertThat(Arrays.stream(MatchReservationRepository.class.getMethods()).map(Method::getName))
                .contains("reserve", "findById", "findActiveForAccount", "recordDecision", "expireDue")
                .doesNotContain("update", "save", "delete", "findAll");
    }

    private boolean attemptReserve(CountDownLatch start, AccountPair pair) throws InterruptedException {
        start.await();
        try {
            reservations.reserve(reservation(pair, UUID.randomUUID(), "RESERVED"));
            return true;
        } catch (DataIntegrityViolationException expected) {
            return false;
        }
    }

    private boolean decideAfter(CountDownLatch start, MatchReservation lease, UUID accountId, Instant decidedAt)
            throws InterruptedException {
        start.await();
        return reservations.recordDecision(lease.id(), accountId, "ACCEPT", 0, decidedAt);
    }

    private void assertInvalid(
            UUID id,
            UUID accountA,
            UUID accountB,
            String mode,
            String language,
            String algorithm,
            String components,
            long leaseVersion,
            String state,
            String reservedTime,
            String expiryTime) {
        assertThatThrownBy(() -> new JdbcTemplate(dataSource)
                        .update(
                                """
                        INSERT INTO minduel.match_reservation
                            (id,account_a_id,account_b_id,mode,language,algorithm_version,
                             score_components,lease_version,reserved_at,expires_at,state)
                        VALUES (?,?,?,?,?,?,CAST(? AS jsonb),?,?,?,?)
                        """,
                                id,
                                accountA,
                                accountB,
                                mode,
                                language,
                                algorithm,
                                components,
                                leaseVersion,
                                java.sql.Timestamp.from(Instant.parse("2026-07-18T" + reservedTime)),
                                java.sql.Timestamp.from(Instant.parse("2026-07-18T" + expiryTime)),
                                state))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private AccountPair insertAccounts() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        jdbc.update("INSERT INTO minduel.account (id,status) VALUES (?,'ACTIVE'),(?,'ACTIVE')", first, second);
        return first.toString().compareTo(second.toString()) < 0
                ? new AccountPair(first, second)
                : new AccountPair(second, first);
    }

    private static MatchReservation reservation(AccountPair pair, UUID id, String state) {
        return new MatchReservation(
                id,
                pair.accountAId(),
                pair.accountBId(),
                "RANDOM",
                "en",
                null,
                "matching-v1",
                Map.of("compatibility", 0.75),
                0,
                Instant.parse("2026-07-18T12:00:00Z"),
                Instant.parse("2026-07-18T12:05:00Z"),
                state,
                null,
                null);
    }

    private static String explain(JdbcTemplate jdbc, String predicate) {
        return String.join(
                "\n", jdbc.queryForList("EXPLAIN SELECT * FROM minduel.match_reservation " + predicate, String.class));
    }

    private static String migrationLocations() {
        Path current = Path.of("").toAbsolutePath();
        while (current != null) {
            Path application = current.resolve("backend/application/src/main/resources/db/migration");
            Path identity = current.resolve("backend/identity/src/main/resources/db/migration");
            if (Files.isDirectory(application) && Files.isDirectory(identity)) {
                return locations(application, identity);
            }
            application = current.resolve("application/src/main/resources/db/migration");
            identity = current.resolve("identity/src/main/resources/db/migration");
            if (Files.isDirectory(application) && Files.isDirectory(identity)) {
                return locations(application, identity);
            }
            current = current.getParent();
        }
        throw new IllegalStateException("Cannot locate prerequisite database migrations");
    }

    private static String locations(Path application, Path identity) {
        return "filesystem:" + application.toAbsolutePath().toString().replace('\\', '/')
                + ",filesystem:" + identity.toAbsolutePath().toString().replace('\\', '/')
                + ",classpath:db/migration";
    }

    private record AccountPair(UUID accountAId, UUID accountBId) {}

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @EntityScan(basePackageClasses = MatchReservationEntity.class)
    @EnableJpaRepositories(basePackageClasses = SpringDataMatchReservationRepository.class)
    static class PersistenceTestConfiguration {}
}
