package com.minduel.profile.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minduel.profile.domain.ParticipantProfile;
import com.minduel.profile.domain.ProfileTextRules;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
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
import org.springframework.dao.OptimisticLockingFailureException;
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
@Import(ParticipantProfileRepositoryAdapter.class)
@Testcontainers
class ParticipantProfileRepositoryTest {
    private static final DockerImageName POSTGRES_18 = DockerImageName.parse(
                    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938")
            .asCompatibleSubstituteFor("postgres");

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer(POSTGRES_18)
            .withDatabaseName("minduel_participant_profile_repository")
            .withUsername("postgres")
            .withPassword("test-only");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        ProfileRepositoryMigrations.migrate(postgres, migrationLocations());
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("spring.flyway.locations", ParticipantProfileRepositoryTest::migrationLocations);
    }

    @Autowired
    private ParticipantProfileRepositoryAdapter profiles;

    @Autowired
    private DataSource dataSource;

    @Test
    void insertsAndExecutesOwnedAndCanonicalAliasQueries() {
        Ownership ownership = insertOwnership();
        ParticipantProfile created = profiles.create(profile(ownership, "Minduel Player", 0, 0));

        assertThat(profiles.findByAccountId(ownership.accountId())).contains(created);
        assertThat(profiles.findByCanonicalAlias("minduel player"))
                .map(ParticipantProfile::accountId)
                .contains(ownership.accountId());
    }

    @Test
    void languageAndForeignKeyConstraintsAreEnforced() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);

        assertThatThrownBy(() -> jdbc.update("""
                        INSERT INTO minduel.participant_profile
                            (account_id, alias, alias_canonical, avatar_id, language)
                        VALUES (?, 'Player', 'player', ?, 'de')
                        """, UUID.randomUUID(), UUID.randomUUID()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void duplicateCanonicalAliasIsForbidden() {
        Ownership first = insertOwnership();
        Ownership second = insertOwnership();
        profiles.create(profile(first, "Shared Alias", 0, 0));

        assertThatThrownBy(() -> profiles.create(profile(second, "Shared Alias", 0, 0)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentCanonicalAliasClaimPermitsExactlyOneWinner() throws Exception {
        Ownership first = insertOwnership();
        Ownership second = insertOwnership();
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var firstClaim = executor.submit(() -> attemptCreate(start, first));
            var secondClaim = executor.submit(() -> attemptCreate(start, second));
            start.countDown();

            assertThat(java.util.Arrays.asList(firstClaim.get(), secondClaim.get()))
                    .containsExactlyInAnyOrder(true, false);
        }
    }

    @Test
    void staleConcurrentWriterIsRejectedByJpaVersion() {
        Ownership ownership = insertOwnership();
        ParticipantProfile original = profiles.create(profile(ownership, "Initial Alias", 0, 0));
        ParticipantProfile firstWriter = profile(ownership, "First Writer", original.version(), 1);
        ParticipantProfile staleWriter = profile(ownership, "Stale Writer", original.version(), 2);

        ParticipantProfile updated = profiles.update(firstWriter);

        assertThat(updated.version()).isGreaterThan(original.version());
        assertThatThrownBy(() -> profiles.update(staleWriter)).isInstanceOf(OptimisticLockingFailureException.class);
    }

    @Test
    void primaryQueriesUseCanonicalAliasAndAvatarIndexes() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("SET LOCAL enable_seqscan = off");
        String aliasPlan = String.join(
                "\n",
                jdbc.queryForList(
                        "EXPLAIN SELECT * FROM minduel.participant_profile WHERE alias_canonical='player'",
                        String.class));
        String avatarPlan = String.join(
                "\n",
                jdbc.queryForList(
                        "EXPLAIN SELECT * FROM minduel.participant_profile "
                                + "WHERE avatar_id='018f6f5e-7b2c-7a41-8f6a-9d49f2d81c30'::uuid",
                        String.class));

        assertThat(aliasPlan).contains("uq_participant_profile_active_alias_canonical");
        assertThat(avatarPlan).contains("idx_participant_profile_avatar_id");
    }

    private boolean attemptCreate(CountDownLatch start, Ownership ownership) throws InterruptedException {
        start.await();
        try {
            profiles.create(profile(ownership, "Concurrent Alias", 0, 0));
            return true;
        } catch (DataIntegrityViolationException expected) {
            return false;
        }
    }

    private Ownership insertOwnership() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        UUID accountId = UUID.randomUUID();
        UUID avatarId = UUID.randomUUID();
        jdbc.update("INSERT INTO minduel.account (id, status) VALUES (?, 'ACTIVE')", accountId);
        jdbc.update("""
                INSERT INTO minduel.avatar
                    (id, version, asset_key, alt_en, alt_ar, lifecycle, licence_ref, content_hash)
                VALUES (?, 1, 'avatar.png', 'Avatar', 'صورة رمزية', 'ACTIVE', 'licence', ?)
                """, avatarId, "a".repeat(64));
        return new Ownership(accountId, avatarId);
    }

    private static ParticipantProfile profile(Ownership ownership, String alias, long version, long offset) {
        Instant createdAt = Instant.parse("2026-07-18T12:00:00Z");
        return new ParticipantProfile(
                ownership.accountId(),
                ProfileTextRules.normalizeAlias(alias),
                ProfileTextRules.canonicalAlias(alias),
                ownership.avatarId(),
                Optional.of("A short profile"),
                Optional.empty(),
                Optional.empty(),
                "en",
                version,
                createdAt,
                createdAt.plusSeconds(offset));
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

    private record Ownership(UUID accountId, UUID avatarId) {}
}
