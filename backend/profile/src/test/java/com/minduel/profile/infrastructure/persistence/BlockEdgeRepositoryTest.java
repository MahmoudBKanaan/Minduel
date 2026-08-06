package com.minduel.profile.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minduel.profile.domain.BlockEdge;
import com.minduel.profile.domain.BlockEdgeRepository;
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
import org.springframework.dao.DataAccessException;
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
@Import(BlockEdgeRepositoryAdapter.class)
@Testcontainers
class BlockEdgeRepositoryTest {
    private static final DockerImageName POSTGRES_18 = DockerImageName.parse(
                    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938")
            .asCompatibleSubstituteFor("postgres");

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer(POSTGRES_18)
            .withDatabaseName("minduel_block_edge_repository")
            .withUsername("postgres")
            .withPassword("test-only");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        ProfileRepositoryMigrations.migrate(postgres, migrationLocations());
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("spring.flyway.locations", BlockEdgeRepositoryTest::migrationLocations);
    }

    @Autowired
    private BlockEdgeRepositoryAdapter edges;

    @Autowired
    private DataSource dataSource;

    @Test
    void insertsAndFindsActiveEdgesInEitherDirection() {
        UUID blocker = insertAccount();
        UUID blocked = insertAccount();
        BlockEdge edge = edges.create(edge(UUID.randomUUID(), blocker, blocked));

        assertThat(edges.findActiveBlockedBy(blocker)).extracting(BlockEdge::id).containsExactly(edge.id());
        assertThat(edges.existsActiveBetween(blocker, blocked)).isTrue();
        assertThat(edges.existsActiveBetween(blocked, blocker)).isTrue();
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void foreignKeysSelfBlockContextAndLifecycleConstraintsAreEnforced() {
        UUID first = insertAccount();
        UUID second = insertAccount();

        assertInvalidInsert(first, first, "BATTLE", null, null);
        assertInvalidInsert(first, second, "UNKNOWN", null, null);
        assertInvalidInsert(first, UUID.randomUUID(), "REPORT", null, null);
        assertInvalidInsert(
                first, second, "HISTORY", Instant.parse("2026-07-18T09:00:00Z"), Instant.parse("2026-07-18T08:00:00Z"));
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void duplicateActiveDirectionalPairIsForbiddenButReverseDirectionIsIndependent() {
        UUID first = insertAccount();
        UUID second = insertAccount();
        edges.create(edge(UUID.randomUUID(), first, second));

        assertThatThrownBy(() -> edges.create(edge(UUID.randomUUID(), first, second)))
                .isInstanceOf(DataAccessException.class);
        assertThat(edges.create(edge(UUID.randomUUID(), second, first))).isNotNull();
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentDuplicateActivePairPermitsExactlyOneWinner() throws Exception {
        UUID blocker = insertAccount();
        UUID blocked = insertAccount();
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> attemptCreate(start, blocker, blocked));
            var second = executor.submit(() -> attemptCreate(start, blocker, blocked));
            start.countDown();

            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
    }

    @Test
    void ownerScopedRemovalIsAnAtomicSingleWinnerAndAllowsLaterReblock() {
        UUID blocker = insertAccount();
        UUID blocked = insertAccount();
        BlockEdge original = edges.create(edge(UUID.randomUUID(), blocker, blocked));
        Instant removedAt = Instant.parse("2026-07-18T13:00:00Z");

        assertThat(edges.removeOwnedActive(original.id(), blocked, removedAt)).isFalse();
        assertThat(edges.removeOwnedActive(original.id(), blocker, removedAt)).isTrue();
        assertThat(edges.removeOwnedActive(original.id(), blocker, removedAt.plusSeconds(1)))
                .isFalse();
        assertThat(edges.existsActiveBetween(blocker, blocked)).isFalse();
        assertThat(edges.create(edge(UUID.randomUUID(), blocker, blocked))).isNotNull();
    }

    @Test
    void bidirectionalQueriesUseTheirPartialIndexes() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("SET LOCAL enable_seqscan = off");
        String blockerPlan = explain(jdbc, "blocker_account_id", "blocked_account_id");
        String blockedPlan = explain(jdbc, "blocked_account_id", "blocker_account_id");

        assertThat(blockerPlan)
                .containsAnyOf(
                        "uq_block_edge_active_pair", "idx_block_edge_active_blocker", "idx_block_edge_active_blocked");
        assertThat(blockedPlan).contains("idx_block_edge_active_blocked");
    }

    @Test
    void repositoryExposesOnlyDomainSpecificCommandsAndQueries() {
        assertThat(Arrays.stream(BlockEdgeRepository.class.getMethods()).map(Method::getName))
                .contains("create", "existsActiveBetween", "findActiveBlockedBy", "removeOwnedActive")
                .doesNotContain("update", "save", "delete", "findAll");
    }

    private boolean attemptCreate(CountDownLatch start, UUID blocker, UUID blocked) throws InterruptedException {
        start.await();
        try {
            edges.create(edge(UUID.randomUUID(), blocker, blocked));
            return true;
        } catch (DataIntegrityViolationException expected) {
            return false;
        }
    }

    private void assertInvalidInsert(UUID blocker, UUID blocked, String context, Instant createdAt, Instant removedAt) {
        Instant created = createdAt == null ? Instant.parse("2026-07-18T12:00:00Z") : createdAt;
        assertThatThrownBy(() -> new JdbcTemplate(dataSource)
                        .update("""
                        INSERT INTO minduel.block_edge
                            (id, blocker_account_id, blocked_account_id, context_type, created_at, removed_at)
                        VALUES (?, ?, ?, ?, ?, ?)
                        """, UUID.randomUUID(), blocker, blocked, context, created, removedAt))
                .isInstanceOf(DataAccessException.class);
    }

    private static String explain(JdbcTemplate jdbc, String firstColumn, String secondColumn) {
        return String.join(
                "\n",
                jdbc.queryForList(
                        "EXPLAIN SELECT * FROM minduel.block_edge WHERE " + firstColumn
                                + "='018f6f5e-7b2c-7a41-8f6a-9d49f2d81c30'::uuid AND " + secondColumn
                                + "='018f6f5e-7b2c-7a41-8f6a-9d49f2d81c31'::uuid AND removed_at IS NULL",
                        String.class));
    }

    private UUID insertAccount() {
        UUID id = UUID.randomUUID();
        new JdbcTemplate(dataSource).update("INSERT INTO minduel.account (id, status) VALUES (?, 'ACTIVE')", id);
        return id;
    }

    private static BlockEdge edge(UUID id, UUID blocker, UUID blocked) {
        return new BlockEdge(
                id, blocker, blocked, "BATTLE", UUID.randomUUID(), Instant.parse("2026-07-18T12:00:00Z"), null);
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
}
