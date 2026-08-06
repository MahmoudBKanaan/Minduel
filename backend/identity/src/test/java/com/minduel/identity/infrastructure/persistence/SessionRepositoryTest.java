package com.minduel.identity.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minduel.identity.domain.Session;
import com.minduel.identity.domain.SessionRepository;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Arrays;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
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
@ContextConfiguration(classes = AccountRepositoryTest.PersistenceTestConfiguration.class)
@Import(SessionRepositoryAdapter.class)
@Testcontainers
class SessionRepositoryTest {
    private static final DockerImageName POSTGRES_18 = DockerImageName.parse(
                    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938")
            .asCompatibleSubstituteFor("postgres");

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer(POSTGRES_18)
            .withDatabaseName("minduel_session_repository")
            .withUsername("postgres")
            .withPassword("test-only");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        IdentityRepositoryMigrations.migrate(postgres, migrationLocations());
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("spring.flyway.locations", SessionRepositoryTest::migrationLocations);
    }

    @Autowired
    private SessionRepositoryAdapter sessions;

    @Autowired
    private DataSource dataSource;

    @Test
    void insertsAndExecutesDomainSpecificQueries() {
        Ownership ownership = insertOwnership();
        Session session = session(UUID.randomUUID(), ownership, UUID.randomUUID(), new byte[] {1, 2, 3});

        Session issued = sessions.issue(session);

        assertThat(sessions.findByFamilyAndRefreshHash(issued.tokenFamilyId(), new byte[] {1, 2, 3}))
                .map(Session::id)
                .contains(issued.id());
        assertThat(sessions.findActiveByAccount(ownership.accountId(), issued.issuedAt()))
                .extracting(Session::id)
                .containsExactly(issued.id());
    }

    @Test
    void expiryAndOwnershipConstraintsAreEnforced() {
        Ownership ownership = insertOwnership();
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);

        assertThatThrownBy(() -> jdbc.update(
                        """
                        INSERT INTO minduel.session
                            (id, account_id, device_id, token_family_id, refresh_token_hash, issued_at, expires_at)
                        VALUES (?, ?, ?, ?, ?, ?::timestamptz, ?::timestamptz)
                        """,
                        UUID.randomUUID(),
                        ownership.accountId(),
                        ownership.deviceId(),
                        UUID.randomUUID(),
                        new byte[] {1},
                        "2026-07-18T12:00:00Z",
                        "2026-07-18T12:00:00Z"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void duplicateFamilyAndRefreshHashAreForbidden() {
        Ownership ownership = insertOwnership();
        UUID familyId = UUID.randomUUID();
        byte[] hash = {7, 8, 9};
        sessions.issue(session(UUID.randomUUID(), ownership, familyId, hash));

        assertThatThrownBy(() -> sessions.issue(session(UUID.randomUUID(), ownership, familyId, hash)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentRotationPermitsExactlyOneWinner() throws Exception {
        Ownership ownership = insertOwnership();
        byte[] originalHash = {10, 11, 12};
        Session issued = sessions.issue(session(UUID.randomUUID(), ownership, UUID.randomUUID(), originalHash));
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> attemptRotation(start, issued, originalHash, new byte[] {13}));
            var second = executor.submit(() -> attemptRotation(start, issued, originalHash, new byte[] {14}));
            start.countDown();

            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
    }

    @Test
    void revocationAndReuseDetectionAreSingleExecutionCommands() {
        Ownership ownership = insertOwnership();
        Session issued = sessions.issue(session(UUID.randomUUID(), ownership, UUID.randomUUID(), new byte[] {15}));
        Instant eventAt = issued.issuedAt().plusSeconds(30);

        assertThat(sessions.markReuseDetected(issued.id(), eventAt)).isTrue();
        assertThat(sessions.markReuseDetected(issued.id(), eventAt.plusSeconds(1)))
                .isFalse();
        assertThat(sessions.revoke(issued.id(), eventAt.plusSeconds(2))).isFalse();
    }

    @Test
    void primaryQueriesUseAccountExpiryAndDeviceIndexes() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("SET LOCAL enable_seqscan = off");
        String accountPlan = String.join(
                "\n",
                jdbc.queryForList(
                        "EXPLAIN SELECT * FROM minduel.session "
                                + "WHERE account_id='00000000-0000-0000-0000-000000000001'::uuid "
                                + "AND expires_at > CURRENT_TIMESTAMP",
                        String.class));
        String devicePlan = String.join(
                "\n",
                jdbc.queryForList(
                        "EXPLAIN SELECT * FROM minduel.session "
                                + "WHERE device_id='00000000-0000-0000-0000-000000000001'::uuid",
                        String.class));

        assertThat(accountPlan).contains("idx_session_account_expires");
        assertThat(devicePlan).contains("idx_session_device_id");
    }

    @Test
    void compareAndSetCommandsReplaceInapplicableVersionLocking() {
        assertThat(Arrays.stream(SessionRepository.class.getMethods()).map(Method::getName))
                .contains("rotate", "revoke", "markReuseDetected")
                .doesNotContain("update", "save", "delete");
    }

    private boolean attemptRotation(CountDownLatch start, Session issued, byte[] expected, byte[] next)
            throws InterruptedException {
        start.await();
        return sessions.rotate(
                issued.id(),
                expected,
                next,
                issued.issuedAt().plusSeconds(60),
                issued.expiresAt().plusSeconds(60));
    }

    private Ownership insertOwnership() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        UUID accountId = UUID.randomUUID();
        UUID deviceId = UUID.randomUUID();
        jdbc.update("INSERT INTO minduel.account (id, status) VALUES (?, 'ACTIVE')", accountId);
        jdbc.update("""
                INSERT INTO minduel.device
                    (id, account_id, display_name, platform, app_version, risk_state)
                VALUES (?, ?, 'Phone', 'ANDROID', '1.0.0', 'NORMAL')
                """, deviceId, accountId);
        return new Ownership(accountId, deviceId);
    }

    private static Session session(UUID id, Ownership ownership, UUID familyId, byte[] refreshHash) {
        Instant issuedAt = Instant.parse("2026-07-18T12:00:00Z");
        return new Session(
                id,
                ownership.accountId(),
                ownership.deviceId(),
                familyId,
                refreshHash,
                Optional.empty(),
                issuedAt,
                issuedAt.plusSeconds(3600),
                Optional.empty(),
                Optional.empty(),
                Optional.empty());
    }

    private static String migrationLocations() {
        Path current = Path.of("").toAbsolutePath();
        while (current != null) {
            for (Path candidate : new Path[] {
                current.resolve("backend/application/src/main/resources/db/migration"),
                current.resolve("application/src/main/resources/db/migration")
            }) {
                if (Files.isDirectory(candidate)) {
                    return "filesystem:"
                            + candidate.toAbsolutePath().toString().replace('\\', '/')
                            + ",classpath:db/migration";
                }
            }
            current = current.getParent();
        }
        throw new IllegalStateException("Cannot locate application database migrations");
    }

    private record Ownership(UUID accountId, UUID deviceId) {}
}
