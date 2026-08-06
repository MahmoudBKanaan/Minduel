package com.minduel.notification.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minduel.notification.domain.PushToken;
import com.minduel.notification.domain.PushTokenRepository;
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
@ContextConfiguration(classes = PushTokenRepositoryTest.PersistenceTestConfiguration.class)
@Import(PushTokenRepositoryAdapter.class)
@Testcontainers
class PushTokenRepositoryTest {
    private static final DockerImageName POSTGRES_18 = DockerImageName.parse(
                    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938")
            .asCompatibleSubstituteFor("postgres");

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer(POSTGRES_18)
            .withDatabaseName("minduel_push_token_repository")
            .withUsername("postgres")
            .withPassword("test-only");

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        NotificationRepositoryMigrations.migrate(postgres);
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("spring.flyway.locations", PushTokenRepositoryTest::migrationLocations);
        registry.add("spring.flyway.enabled", () -> "false");
    }

    @Autowired
    private PushTokenRepositoryAdapter tokens;

    @Autowired
    private DataSource dataSource;

    @Test
    void registersAndQueriesActiveDomainTokensWithoutPlaintextSurface() {
        Ownership ownership = insertOwnership();
        PushToken token = token(ownership, UUID.randomUUID(), new byte[] {1, 2, 3}, new byte[] {4, 5, 6});
        tokens.register(token);
        assertThat(tokens.findById(token.id())).contains(token);
        assertThat(tokens.findByProviderAndLookupHash("FCM", new byte[] {4, 5, 6}))
                .contains(token);
        assertThat(tokens.findActiveByAccount(ownership.accountId())).containsExactly(token);
        assertThat(tokens.findActiveByDevice(ownership.deviceId())).containsExactly(token);
        assertThat(new JdbcTemplate(dataSource)
                        .queryForObject(
                                "SELECT token_ciphertext FROM minduel.push_token WHERE id=?", byte[].class, token.id()))
                .containsExactly(1, 2, 3);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void foreignKeysProviderHashAndTimeConstraintsAreEnforced() {
        Ownership ownership = insertOwnership();
        assertInvalid(
                UUID.randomUUID(),
                ownership.deviceId(),
                "FCM",
                new byte[] {1},
                new byte[] {2},
                "1.0.0",
                CREATED,
                CREATED,
                null);
        assertInvalid(
                ownership.accountId(),
                UUID.randomUUID(),
                "FCM",
                new byte[] {1},
                new byte[] {2},
                "1.0.0",
                CREATED,
                CREATED,
                null);
        assertInvalid(
                ownership.accountId(),
                ownership.deviceId(),
                "APNS",
                new byte[] {1},
                new byte[] {2},
                "1.0.0",
                CREATED,
                CREATED,
                null);
        assertInvalid(
                ownership.accountId(),
                ownership.deviceId(),
                "FCM",
                new byte[] {},
                new byte[] {2},
                "1.0.0",
                CREATED,
                CREATED,
                null);
        assertInvalid(
                ownership.accountId(),
                ownership.deviceId(),
                "FCM",
                new byte[] {1},
                new byte[] {},
                "1.0.0",
                CREATED,
                CREATED,
                null);
        assertInvalid(
                ownership.accountId(),
                ownership.deviceId(),
                "FCM",
                new byte[] {1},
                new byte[] {2},
                " ",
                CREATED,
                CREATED,
                null);
        assertInvalid(
                ownership.accountId(),
                ownership.deviceId(),
                "FCM",
                new byte[] {1},
                new byte[] {2},
                "1.0.0",
                CREATED,
                CREATED.minusSeconds(1),
                null);
        assertInvalid(
                ownership.accountId(),
                ownership.deviceId(),
                "FCM",
                new byte[] {1},
                new byte[] {2},
                "1.0.0",
                CREATED,
                CREATED,
                CREATED.minusSeconds(1));
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void duplicateProviderLookupHashAndConcurrentIdentityAreForbidden() throws Exception {
        Ownership ownership = insertOwnership();
        byte[] lookup = {9, 9, 9};
        tokens.register(token(ownership, UUID.randomUUID(), new byte[] {1}, lookup));
        assertThatThrownBy(() -> tokens.register(token(ownership, UUID.randomUUID(), new byte[] {2}, lookup)))
                .isInstanceOf(DataIntegrityViolationException.class);

        UUID concurrentId = UUID.randomUUID();
        Ownership concurrent = insertOwnership();
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(
                    () -> registerAfter(start, token(concurrent, concurrentId, new byte[] {3}, new byte[] {7})));
            var second = executor.submit(
                    () -> registerAfter(start, token(concurrent, concurrentId, new byte[] {3}, new byte[] {7})));
            start.countDown();
            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void optimisticInvalidateAllowsOneWriterAndRejectsStaleState() throws Exception {
        PushToken token = tokens.register(token(insertOwnership(), UUID.randomUUID(), new byte[] {1}, new byte[] {8}));
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> invalidateAfter(start, token.id(), INVALIDATED));
            var second = executor.submit(() -> invalidateAfter(start, token.id(), INVALIDATED.plusSeconds(1)));
            start.countDown();
            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
        assertThat(tokens.invalidate(token.id(), INVALIDATED.plusSeconds(2))).isFalse();
        assertThat(tokens.touch(token.id(), INVALIDATED.plusSeconds(3))).isFalse();
        assertThat(tokens.findActiveByAccount(token.accountId())).isEmpty();
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void primaryQueriesHaveSupportingIndexes() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("SET enable_seqscan = off");
        assertThat(explain(
                        jdbc,
                        "WHERE account_id='00000000-0000-0000-0000-000000000001' "
                                + "AND invalidated_at IS NULL ORDER BY last_used_at DESC"))
                .contains("idx_push_token_account_active");
        assertThat(explain(jdbc, "WHERE device_id='00000000-0000-0000-0000-000000000001'"))
                .contains("idx_push_token_device");
        assertThat(explain(jdbc, "WHERE provider='FCM' AND token_lookup_hash='\\x010203'::bytea"))
                .contains("uq_push_token_provider_lookup");
    }

    @Test
    void repositoryBoundaryExposesOnlyDomainOperations() {
        assertThat(PushTokenRepository.class.getDeclaredMethods())
                .extracting(Method::getName)
                .containsExactlyInAnyOrder(
                        "register",
                        "findById",
                        "findByProviderAndLookupHash",
                        "findActiveByAccount",
                        "findActiveByDevice",
                        "touch",
                        "invalidate");
        assertThat(PushTokenRepository.class.getDeclaredMethods())
                .allSatisfy(method -> assertThat(method.getReturnType()).isNotEqualTo(PushTokenEntity.class));
    }

    private boolean registerAfter(CountDownLatch start, PushToken token) throws InterruptedException {
        start.await();
        try {
            tokens.register(token);
            return true;
        } catch (DataIntegrityViolationException expected) {
            return false;
        }
    }

    private boolean invalidateAfter(CountDownLatch start, UUID id, Instant at) throws InterruptedException {
        start.await();
        return tokens.invalidate(id, at);
    }

    private void assertInvalid(
            UUID accountId,
            UUID deviceId,
            String provider,
            byte[] ciphertext,
            byte[] lookup,
            String appVersion,
            Instant createdAt,
            Instant lastUsedAt,
            Instant invalidatedAt) {
        assertThatThrownBy(() -> new JdbcTemplate(dataSource)
                        .update(
                                """
                        INSERT INTO minduel.push_token
                            (id,account_id,device_id,provider,token_ciphertext,token_lookup_hash,
                             app_version,created_at,last_used_at,invalidated_at)
                        VALUES (?,?,?,?,?,?,?,?,?,?)
                        """,
                                UUID.randomUUID(),
                                accountId,
                                deviceId,
                                provider,
                                ciphertext,
                                lookup,
                                appVersion,
                                Timestamp.from(createdAt),
                                Timestamp.from(lastUsedAt),
                                invalidatedAt == null ? null : Timestamp.from(invalidatedAt)))
                .isInstanceOf(DataIntegrityViolationException.class);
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

    private static PushToken token(Ownership ownership, UUID id, byte[] ciphertext, byte[] lookup) {
        return new PushToken(
                id,
                ownership.accountId(),
                ownership.deviceId(),
                "FCM",
                ciphertext,
                lookup,
                "1.0.0",
                CREATED,
                CREATED,
                null);
    }

    private static String explain(JdbcTemplate jdbc, String predicate) {
        return String.join(
                "\n", jdbc.queryForList("EXPLAIN SELECT * FROM minduel.push_token " + predicate, String.class));
    }

    private static String migrationLocations() {
        Path current = Path.of("").toAbsolutePath();
        while (current != null) {
            Path application = current.resolve("backend/application/src/main/resources/db/migration");
            Path identity = current.resolve("backend/identity/src/main/resources/db/migration");
            if (Files.isDirectory(application) && Files.isDirectory(identity)) {
                return "filesystem:" + application.toAbsolutePath().toString().replace('\\', '/')
                        + ",filesystem:" + identity.toAbsolutePath().toString().replace('\\', '/')
                        + ",classpath:db/migration";
            }
            current = current.getParent();
        }
        throw new IllegalStateException("Cannot locate prerequisite database migrations");
    }

    private static final Instant CREATED = Instant.parse("2026-07-18T12:00:00Z");
    private static final Instant INVALIDATED = CREATED.plusSeconds(30);

    private record Ownership(UUID accountId, UUID deviceId) {}

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @EntityScan(basePackageClasses = PushTokenEntity.class)
    @EnableJpaRepositories(basePackageClasses = SpringDataPushTokenRepository.class)
    static class PersistenceTestConfiguration {}
}
