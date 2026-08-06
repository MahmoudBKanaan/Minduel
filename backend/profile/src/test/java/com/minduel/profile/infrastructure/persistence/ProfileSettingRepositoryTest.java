package com.minduel.profile.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minduel.profile.domain.ProfileSetting;
import com.minduel.profile.domain.ProfileSettingRepository;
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
@ContextConfiguration(classes = AvatarRepositoryTest.PersistenceTestConfiguration.class)
@Import(ProfileSettingRepositoryAdapter.class)
@Testcontainers
class ProfileSettingRepositoryTest {
    private static final DockerImageName POSTGRES_18 = DockerImageName.parse(
                    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938")
            .asCompatibleSubstituteFor("postgres");

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer(POSTGRES_18)
            .withDatabaseName("minduel_profile_setting_repository")
            .withUsername("postgres")
            .withPassword("test-only");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        ProfileRepositoryMigrations.migrate(postgres, migrationLocations());
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("spring.flyway.locations", ProfileSettingRepositoryTest::migrationLocations);
    }

    @Autowired
    private ProfileSettingRepositoryAdapter settings;

    @Autowired
    private DataSource dataSource;

    @Test
    void insertsAndPreservesIndependentVisibilityAndMatchingChoices() {
        UUID accountId = insertAccount();
        ProfileSetting visibleOnly =
                settings.create(setting(UUID.randomUUID(), accountId, "country_band", true, false));
        ProfileSetting matchingOnly =
                settings.create(setting(UUID.randomUUID(), accountId, "education_band", false, true));

        assertThat(settings.findByAccountAndField(accountId, "country_band")).contains(visibleOnly);
        assertThat(settings.findByAccount(accountId)).containsExactly(visibleOnly, matchingOnly);
        assertThat(visibleOnly.visible()).isTrue();
        assertThat(visibleOnly.matchingEnabled()).isFalse();
        assertThat(matchingOnly.visible()).isFalse();
        assertThat(matchingOnly.matchingEnabled()).isTrue();
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void ownerAndNonblankFieldConstraintsAreEnforced() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);

        assertThatThrownBy(() -> jdbc.update("""
                        INSERT INTO minduel.profile_setting
                            (id, account_id, field_name, visible, matching_enabled)
                        VALUES (?, ?, ' ', true, false)
                        """, UUID.randomUUID(), UUID.randomUUID()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void duplicateAccountFieldSettingIsForbidden() {
        UUID accountId = insertAccount();
        settings.create(setting(UUID.randomUUID(), accountId, "bio", true, false));

        assertThatThrownBy(() -> settings.create(setting(UUID.randomUUID(), accountId, "bio", false, true)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentDuplicateSettingPermitsExactlyOneWinner() throws Exception {
        UUID accountId = insertAccount();
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> attemptCreate(start, accountId));
            var second = executor.submit(() -> attemptCreate(start, accountId));
            start.countDown();

            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
    }

    @Test
    void timestampCompareAndSetRejectsStaleControlUpdate() {
        UUID accountId = insertAccount();
        ProfileSetting original = settings.create(setting(UUID.randomUUID(), accountId, "interests", false, false));

        assertThat(settings.updateControls(original, true, false)).isTrue();
        assertThat(settings.updateControls(original, false, true)).isFalse();
    }

    @Test
    void primaryAccountFieldQueryUsesUniqueIndex() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("SET LOCAL enable_seqscan = off");
        String plan = String.join(
                "\n",
                jdbc.queryForList(
                        "EXPLAIN SELECT * FROM minduel.profile_setting "
                                + "WHERE account_id='018f6f5e-7b2c-7a41-8f6a-9d49f2d81c30'::uuid "
                                + "AND field_name='bio'",
                        String.class));

        assertThat(plan).contains("uq_profile_setting_account_field");
    }

    @Test
    void timestampCompareAndSetSubstitutesForAbsentVersionColumn() {
        assertThat(Arrays.stream(ProfileSettingRepository.class.getMethods()).map(Method::getName))
                .contains("updateControls")
                .doesNotContain("update", "save", "delete");
    }

    private boolean attemptCreate(CountDownLatch start, UUID accountId) throws InterruptedException {
        start.await();
        try {
            settings.create(setting(UUID.randomUUID(), accountId, "country_band", true, false));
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

    private static ProfileSetting setting(
            UUID id, UUID accountId, String fieldName, boolean visible, boolean matchingEnabled) {
        return new ProfileSetting(
                id, accountId, fieldName, visible, matchingEnabled, Instant.parse("2026-07-18T12:00:00Z"));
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
        return "filesystem:"
                + application.toAbsolutePath().toString().replace('\\', '/')
                + ",filesystem:"
                + identity.toAbsolutePath().toString().replace('\\', '/')
                + ",classpath:db/migration";
    }
}
