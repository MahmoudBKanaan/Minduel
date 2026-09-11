package com.minduel.profile.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minduel.profile.domain.Avatar;
import com.minduel.profile.domain.AvatarRepository;
import jakarta.persistence.PersistenceException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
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
import org.springframework.dao.DataAccessException;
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
@ContextConfiguration(classes = AvatarRepositoryTest.PersistenceTestConfiguration.class)
@Import(AvatarRepositoryAdapter.class)
@Testcontainers
class AvatarRepositoryTest {
    private static final DockerImageName POSTGRES_18 = DockerImageName.parse(
                    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938")
            .asCompatibleSubstituteFor("postgres");

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer(POSTGRES_18)
            .withDatabaseName("minduel_avatar_repository")
            .withUsername("postgres")
            .withPassword("test-only");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        ProfileRepositoryMigrations.migrate(postgres, migrationLocations());
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("spring.flyway.locations", AvatarRepositoryTest::migrationLocations);
    }

    @Autowired
    private AvatarRepositoryAdapter avatars;

    @Autowired
    private DataSource dataSource;

    @Test
    void insertsFindsAndListsActiveAvatars() {
        Avatar draft = avatars.createDraft(avatar(UUID.randomUUID(), 1));

        assertThat(avatars.findByIdAndVersion(draft.id(), 1)).contains(draft);
        assertThat(avatars.activate(draft.id(), 1)).isTrue();
        assertThat(avatars.findActive()).extracting(Avatar::id).contains(draft.id());
    }

    @Test
    void versionAndContentHashConstraintsAreEnforced() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);

        assertThatThrownBy(() -> jdbc.update("""
                        INSERT INTO minduel.avatar
                            (id, version, asset_key, alt_en, alt_ar, lifecycle, licence_ref, content_hash)
                        VALUES (?, 0, 'avatar.png', 'Avatar', 'صورة رمزية', 'DRAFT', 'licence', 'invalid')
                        """, UUID.randomUUID()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void duplicateAvatarIdentifierAndVersionAreForbidden() {
        Avatar avatar = avatar(UUID.randomUUID(), 1);
        avatars.createDraft(avatar);

        assertThatThrownBy(() -> avatars.createDraft(avatar))
                .isInstanceOfAny(DataIntegrityViolationException.class, PersistenceException.class);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentActivationPermitsExactlyOneWinner() throws Exception {
        Avatar draft = avatars.createDraft(avatar(UUID.randomUUID(), 1));
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> attemptActivation(start, draft));
            var second = executor.submit(() -> attemptActivation(start, draft));
            start.countDown();

            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
    }

    @Test
    void activeAssetIdentityCannotBeChanged() {
        Avatar draft = avatars.createDraft(avatar(UUID.randomUUID(), 1));
        avatars.activate(draft.id(), 1);

        assertThatThrownBy(() -> new JdbcTemplate(dataSource)
                        .update("UPDATE minduel.avatar SET content_hash=? WHERE id=?", "b".repeat(64), draft.id()))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void primaryActiveQueryUsesLifecycleIndex() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("SET LOCAL enable_seqscan = off");
        String plan = String.join(
                "\n", jdbc.queryForList("EXPLAIN SELECT * FROM minduel.avatar WHERE lifecycle='ACTIVE'", String.class));

        assertThat(plan).contains("idx_avatar_lifecycle");
    }

    @Test
    void expectedStateTransitionsReplaceJpaOptimisticVersioning() {
        assertThat(Arrays.stream(AvatarRepository.class.getMethods()).map(Method::getName))
                .contains("activate", "retire")
                .doesNotContain("update", "save", "delete");
    }

    private boolean attemptActivation(CountDownLatch start, Avatar draft) throws InterruptedException {
        start.await();
        return avatars.activate(draft.id(), draft.version());
    }

    private static Avatar avatar(UUID id, int version) {
        return new Avatar(
                id,
                version,
                "avatars/guide-v1.png",
                "Guide avatar",
                "صورة الدليل الرمزية",
                "DRAFT",
                "licence://curated/avatar-guide",
                "a".repeat(64));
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

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @EntityScan(basePackageClasses = AvatarEntity.class)
    @EnableJpaRepositories(basePackageClasses = SpringDataAvatarRepository.class)
    static class PersistenceTestConfiguration {}
}
