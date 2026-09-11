package com.minduel.profile.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minduel.profile.domain.ContentBoundary;
import com.minduel.profile.domain.ContentBoundaryRepository;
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
@Import(ContentBoundaryRepositoryAdapter.class)
@Testcontainers
class ContentBoundaryRepositoryTest {
    private static final DockerImageName POSTGRES_18 = DockerImageName.parse(
                    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938")
            .asCompatibleSubstituteFor("postgres");

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer(POSTGRES_18)
            .withDatabaseName("minduel_content_boundary_repository")
            .withUsername("postgres")
            .withPassword("test-only");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        ProfileRepositoryMigrations.migrate(postgres, migrationLocations());
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("spring.flyway.locations", ContentBoundaryRepositoryTest::migrationLocations);
    }

    @Autowired
    private ContentBoundaryRepositoryAdapter boundaries;

    @Autowired
    private DataSource dataSource;

    @Test
    void insertsAndQueriesOnlyExcludedBoundariesForTheOwningAccount() {
        UUID accountId = insertAccount();
        ContentBoundary violence = boundaries.create(boundary(UUID.randomUUID(), accountId, "violence", true));
        boundaries.create(boundary(UUID.randomUUID(), accountId, "politics", false));

        assertThat(boundaries.findByAccountAndCode(accountId, "violence")).contains(violence);
        assertThat(boundaries.findExcludedByAccount(accountId)).containsExactly(violence);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void ownerAndNonblankCodeConstraintsAreEnforced() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        UUID accountId = insertAccount();

        assertThatThrownBy(() -> jdbc.update("""
                        INSERT INTO minduel.content_boundary
                            (id, account_id, boundary_code, excluded)
                        VALUES (?, ?, ' ', true)
                        """, UUID.randomUUID(), accountId))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("""
                        INSERT INTO minduel.content_boundary
                            (id, account_id, boundary_code, excluded)
                        VALUES (?, ?, 'violence', true)
                        """, UUID.randomUUID(), UUID.randomUUID()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void duplicateAccountBoundaryCodeIsForbidden() {
        UUID accountId = insertAccount();
        boundaries.create(boundary(UUID.randomUUID(), accountId, "religion", true));

        assertThatThrownBy(() -> boundaries.create(boundary(UUID.randomUUID(), accountId, "religion", false)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentDuplicateBoundaryPermitsExactlyOneWinner() throws Exception {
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
    void timestampCompareAndSetRejectsStaleExclusionUpdate() {
        UUID accountId = insertAccount();
        ContentBoundary original = boundaries.create(boundary(UUID.randomUUID(), accountId, "strong_language", false));

        assertThat(boundaries.updateExclusion(original, true)).isTrue();
        assertThat(boundaries.updateExclusion(original, false)).isFalse();
    }

    @Test
    void primaryAccountAndCodeQueryUsesUniqueIndex() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("SET LOCAL enable_seqscan = off");
        String plan = String.join(
                "\n",
                jdbc.queryForList(
                        "EXPLAIN SELECT * FROM minduel.content_boundary "
                                + "WHERE account_id='018f6f5e-7b2c-7a41-8f6a-9d49f2d81c30'::uuid "
                                + "AND boundary_code='violence'",
                        String.class));

        assertThat(plan).contains("uq_content_boundary_account_code");
    }

    @Test
    void repositoryExposesDomainCommandsAndUsesTimestampCasWithoutVersionColumn() {
        assertThat(Arrays.stream(ContentBoundaryRepository.class.getMethods()).map(Method::getName))
                .contains("create", "findByAccountAndCode", "findExcludedByAccount", "updateExclusion")
                .doesNotContain("update", "save", "delete");
    }

    private boolean attemptCreate(CountDownLatch start, UUID accountId) throws InterruptedException {
        start.await();
        try {
            boundaries.create(boundary(UUID.randomUUID(), accountId, "violence", true));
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

    private static ContentBoundary boundary(UUID id, UUID accountId, String code, boolean excluded) {
        return new ContentBoundary(id, accountId, code, excluded, Instant.parse("2026-07-18T12:00:00Z"));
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
