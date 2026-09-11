package com.minduel.notification.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minduel.notification.domain.NotificationPreference;
import com.minduel.notification.domain.NotificationPreferenceRepository;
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
@ContextConfiguration(classes = NotificationPreferenceRepositoryTest.PersistenceTestConfiguration.class)
@Import(NotificationPreferenceRepositoryAdapter.class)
@Testcontainers
class NotificationPreferenceRepositoryTest {
    private static final DockerImageName POSTGRES_18 = DockerImageName.parse(
                    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938")
            .asCompatibleSubstituteFor("postgres");

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer(POSTGRES_18)
            .withDatabaseName("minduel_notification_preference_repository")
            .withUsername("postgres")
            .withPassword("test-only");

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        NotificationRepositoryMigrations.migrate(postgres);
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("spring.flyway.locations", NotificationPreferenceRepositoryTest::migrationLocations);
        registry.add("spring.flyway.enabled", () -> "false");
    }

    @Autowired
    private NotificationPreferenceRepositoryAdapter preferences;

    @Autowired
    private DataSource dataSource;

    @Test
    void createsAndQueriesDomainPreferences() {
        UUID accountId = insertAccount();
        NotificationPreference preference = preference(accountId, true, false, 0);
        NotificationPreference created = preferences.create(preference);
        assertThat(created.accountId()).isEqualTo(accountId);
        assertThat(created.securityEnabled()).isTrue();
        assertThat(preferences.findByAccountId(accountId)).isPresent();
        assertThat(preferences.findByAccountId(accountId).orElseThrow().matchEnabled())
                .isTrue();
        assertThat(preferences.findByAccountId(accountId).orElseThrow().marketingEnabled())
                .isFalse();
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void foreignKeySecurityAndVersionConstraintsAreEnforced() {
        UUID accountId = insertAccount();
        assertInvalid(UUID.randomUUID(), true, true, 0);
        assertInvalid(accountId, false, true, 0);
        assertInvalid(accountId, true, true, -1);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void duplicateAndConcurrentAccountRowsAreForbidden() throws Exception {
        UUID accountId = insertAccount();
        preferences.create(preference(accountId, true, false, 0));
        assertThatThrownBy(() -> preferences.create(preference(accountId, false, true, 0)))
                .isInstanceOf(DataIntegrityViolationException.class);

        UUID concurrentAccount = insertAccount();
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> createAfter(start, preference(concurrentAccount, true, false, 0)));
            var second = executor.submit(() -> createAfter(start, preference(concurrentAccount, false, true, 0)));
            start.countDown();
            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void optimisticUpdateAllowsOneWriterAndRejectsStaleOrIllegalSecurity() throws Exception {
        UUID accountId = insertAccount();
        preferences.create(preference(accountId, true, false, 0));
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> updateAfter(start, accountId, 0, false, false));
            var second = executor.submit(() -> updateAfter(start, accountId, 0, true, true));
            start.countDown();
            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
        assertThat(preferences.update(accountId, 0, true, true, true, true, false))
                .isFalse();
        assertThat(preferences.update(accountId, 1, true, false, true, true, false))
                .isFalse();
        NotificationPreference current = preferences.findByAccountId(accountId).orElseThrow();
        assertThat(current.version()).isEqualTo(1);
        assertThat(current.securityEnabled()).isTrue();
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void primaryQueriesHaveSupportingIndexes() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("SET enable_seqscan = off");
        assertThat(explain(jdbc, "WHERE account_id='00000000-0000-0000-0000-000000000001'"))
                .containsAnyOf("notification_preference_pkey", "pk_notification_preference");
        assertThat(explain(jdbc, "ORDER BY updated_at DESC")).contains("idx_notification_preference_updated");
    }

    @Test
    void repositoryBoundaryExposesOnlyDomainOperations() {
        assertThat(NotificationPreferenceRepository.class.getDeclaredMethods())
                .extracting(Method::getName)
                .containsExactlyInAnyOrder("create", "findByAccountId", "update");
        assertThat(NotificationPreferenceRepository.class.getDeclaredMethods())
                .allSatisfy(
                        method -> assertThat(method.getReturnType()).isNotEqualTo(NotificationPreferenceEntity.class));
    }

    private boolean createAfter(CountDownLatch start, NotificationPreference preference) throws InterruptedException {
        start.await();
        try {
            preferences.create(preference);
            return true;
        } catch (DataIntegrityViolationException expected) {
            return false;
        }
    }

    private boolean updateAfter(
            CountDownLatch start, UUID accountId, long expectedVersion, boolean matchEnabled, boolean marketingEnabled)
            throws InterruptedException {
        start.await();
        return preferences.update(accountId, expectedVersion, matchEnabled, true, true, true, marketingEnabled);
    }

    private void assertInvalid(UUID accountId, boolean securityEnabled, boolean matchEnabled, long version) {
        assertThatThrownBy(() -> new JdbcTemplate(dataSource)
                        .update(
                                """
                        INSERT INTO minduel.notification_preference
                            (account_id,match_enabled,security_enabled,moderation_enabled,
                             operations_enabled,marketing_enabled,version,updated_at)
                        VALUES (?,?,?,?,?,?,?,?)
                        """,
                                accountId,
                                matchEnabled,
                                securityEnabled,
                                true,
                                true,
                                false,
                                version,
                                Timestamp.from(UPDATED)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private UUID insertAccount() {
        UUID accountId = UUID.randomUUID();
        new JdbcTemplate(dataSource).update("INSERT INTO minduel.account (id, status) VALUES (?, 'ACTIVE')", accountId);
        return accountId;
    }

    private static NotificationPreference preference(
            UUID accountId, boolean matchEnabled, boolean marketingEnabled, long version) {
        return new NotificationPreference(
                accountId, matchEnabled, true, true, true, marketingEnabled, version, UPDATED);
    }

    private static String explain(JdbcTemplate jdbc, String predicate) {
        return String.join(
                "\n",
                jdbc.queryForList("EXPLAIN SELECT * FROM minduel.notification_preference " + predicate, String.class));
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

    private static final Instant UPDATED = Instant.parse("2026-07-18T12:00:00Z");

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @EntityScan(basePackageClasses = NotificationPreferenceEntity.class)
    @EnableJpaRepositories(basePackageClasses = SpringDataNotificationPreferenceRepository.class)
    static class PersistenceTestConfiguration {}
}
