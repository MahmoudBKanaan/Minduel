package com.minduel.identity.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minduel.identity.domain.Device;
import com.minduel.identity.domain.DeviceRepository;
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
@Import(DeviceRepositoryAdapter.class)
@Testcontainers
class DeviceRepositoryTest {
    private static final DockerImageName POSTGRES_18 = DockerImageName.parse(
                    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938")
            .asCompatibleSubstituteFor("postgres");

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer(POSTGRES_18)
            .withDatabaseName("minduel_device_repository")
            .withUsername("postgres")
            .withPassword("test-only");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        IdentityRepositoryMigrations.migrate(postgres, migrationLocations());
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("spring.flyway.locations", DeviceRepositoryTest::migrationLocations);
    }

    @Autowired
    private DeviceRepositoryAdapter devices;

    @Autowired
    private DataSource dataSource;

    @Test
    void insertsAndExecutesOwnedDomainQueries() {
        UUID accountId = insertAccount();
        Device registered = devices.register(device(UUID.randomUUID(), accountId));

        assertThat(devices.findOwnedDevice(accountId, registered.id())).contains(registered);
        assertThat(devices.findActiveByAccountId(accountId)).containsExactly(registered);
    }

    @Test
    void timeAndOwnerConstraintsAreEnforced() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);

        assertThatThrownBy(() -> jdbc.update(
                        """
                        INSERT INTO minduel.device
                            (id, account_id, display_name, platform, app_version, risk_state, created_at, last_seen_at)
                        VALUES (?, ?, 'Phone', 'ANDROID', '1.0.0', 'NORMAL', ?::timestamptz, ?::timestamptz)
                        """, UUID.randomUUID(), UUID.randomUUID(), "2026-07-18T12:00:00Z", "2026-07-18T11:59:59Z"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void duplicateDeviceIdentifierIsForbidden() {
        UUID accountId = insertAccount();
        Device device = device(UUID.randomUUID(), accountId);
        devices.register(device);

        assertThatThrownBy(() -> devices.register(device)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentDuplicateRegistrationPermitsExactlyOneWinner() throws Exception {
        UUID accountId = insertAccount();
        UUID deviceId = UUID.randomUUID();
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> attemptRegistration(start, device(deviceId, accountId)));
            var second = executor.submit(() -> attemptRegistration(start, device(deviceId, accountId)));
            start.countDown();

            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
    }

    @Test
    void conditionalCommandsPreventStaleTimeAndRepeatedRevocation() {
        UUID accountId = insertAccount();
        Device registered = devices.register(device(UUID.randomUUID(), accountId));
        Instant later = registered.lastSeenAt().plusSeconds(10);

        assertThat(devices.recordSeen(accountId, registered.id(), later, "1.1.0"))
                .isTrue();
        assertThat(devices.recordSeen(accountId, registered.id(), later.minusSeconds(1), "1.0.9"))
                .isFalse();
        assertThat(devices.revoke(accountId, registered.id(), later.plusSeconds(1)))
                .isTrue();
        assertThat(devices.revoke(accountId, registered.id(), later.plusSeconds(2)))
                .isFalse();
    }

    @Test
    void primaryAccountQueryUsesAccountLastSeenIndex() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("SET LOCAL enable_seqscan = off");
        String plan = String.join(
                "\n",
                jdbc.queryForList(
                        "EXPLAIN SELECT * FROM minduel.device "
                                + "WHERE account_id = '00000000-0000-0000-0000-000000000001'::uuid "
                                + "ORDER BY last_seen_at DESC",
                        String.class));

        assertThat(plan).contains("idx_device_account_last_seen");
    }

    @Test
    void conditionalCommandsReplaceInapplicableVersionLocking() {
        assertThat(Arrays.stream(DeviceRepository.class.getMethods()).map(Method::getName))
                .contains("recordSeen", "revoke")
                .doesNotContain("update", "save", "delete");
    }

    private boolean attemptRegistration(CountDownLatch start, Device device) throws InterruptedException {
        start.await();
        try {
            devices.register(device);
            return true;
        } catch (DataIntegrityViolationException expected) {
            return false;
        }
    }

    private UUID insertAccount() {
        UUID accountId = UUID.randomUUID();
        new JdbcTemplate(dataSource).update("INSERT INTO minduel.account (id, status) VALUES (?, 'ACTIVE')", accountId);
        return accountId;
    }

    private static Device device(UUID id, UUID accountId) {
        Instant now = Instant.parse("2026-07-18T12:00:00Z");
        return new Device(id, accountId, "Phone", "ANDROID", "1.0.0", "NORMAL", now, now, Optional.empty());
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
}
