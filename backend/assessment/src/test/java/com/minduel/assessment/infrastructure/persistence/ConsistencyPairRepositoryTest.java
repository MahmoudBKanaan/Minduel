package com.minduel.assessment.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minduel.assessment.domain.ConsistencyPair;
import com.minduel.assessment.domain.ConsistencyPairRepository;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Arrays;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import javax.sql.DataSource;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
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
@ContextConfiguration(classes = AffinityDimensionRepositoryTest.PersistenceTestConfiguration.class)
@Import(ConsistencyPairRepositoryAdapter.class)
@Testcontainers
class ConsistencyPairRepositoryTest {
    private static final DockerImageName POSTGRES_18 = DockerImageName.parse(
                    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938")
            .asCompatibleSubstituteFor("postgres");

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer(POSTGRES_18)
            .withDatabaseName("minduel_consistency_pair_repository")
            .withUsername("postgres")
            .withPassword("test-only");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        AssessmentRepositoryMigrations.migrate(postgres, migrationLocations());
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("spring.flyway.locations", ConsistencyPairRepositoryTest::migrationLocations);
    }

    @Autowired
    private ConsistencyPairRepositoryAdapter pairs;

    @Autowired
    private DataSource dataSource;

    @Test
    void insertsAndFindsPairsByVersionAndEitherItemPosition() {
        Catalogue catalogue = insertCatalogue();
        ConsistencyPair pair = pairs.create(pair(catalogue, "SAME", "1.00000"));

        assertThat(pairs.findByVersion(catalogue.versionId())).containsExactly(pair);
        assertThat(pairs.findByVersionAndItem(catalogue.versionId(), catalogue.firstItemId()))
                .containsExactly(pair);
        assertThat(pairs.findByVersionAndItem(catalogue.versionId(), catalogue.secondItemId()))
                .containsExactly(pair);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void foreignKeyDistinctItemRelationWeightAndVersionOwnershipConstraintsAreEnforced() {
        Catalogue catalogue = insertCatalogue();
        assertInvalid(catalogue.versionId(), catalogue.firstItemId(), catalogue.firstItemId(), "SAME", "0.5");
        assertInvalid(catalogue.versionId(), catalogue.firstItemId(), catalogue.secondItemId(), "UNKNOWN", "0.5");
        assertInvalid(catalogue.versionId(), catalogue.firstItemId(), catalogue.secondItemId(), "SAME", "-0.1");
        assertInvalid(catalogue.versionId(), catalogue.firstItemId(), catalogue.secondItemId(), "SAME", "1.1");
        assertInvalid(catalogue.versionId(), catalogue.firstItemId(), UUID.randomUUID(), "SAME", "0.5");

        Catalogue other = insertCatalogue();
        assertInvalid(other.versionId(), catalogue.firstItemId(), catalogue.secondItemId(), "SAME", "0.5");
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void duplicateVersionDirectedPairIsForbidden() {
        Catalogue catalogue = insertCatalogue();
        pairs.create(pair(catalogue, "SAME", "0.50000"));

        assertThatThrownBy(() -> pairs.create(pair(catalogue, "OPPOSED", "0.75000")))
                .isInstanceOfAny(DataAccessException.class, ConstraintViolationException.class);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentDuplicateVersionPairPermitsExactlyOneWinner() throws Exception {
        Catalogue catalogue = insertCatalogue();
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> attemptCreate(start, catalogue));
            var second = executor.submit(() -> attemptCreate(start, catalogue));
            start.countDown();
            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
    }

    @Test
    void primaryQueriesUseVersionAndBidirectionalItemIndexes() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("SET LOCAL enable_seqscan = off");
        assertThat(explain(jdbc, "assessment_version_id"))
                .containsAnyOf("idx_consistency_pair_assessment_version", "uq_consistency_pair_version_items");
        assertThat(explain(jdbc, "first_item_id")).contains("idx_consistency_pair_first_item");
        assertThat(explain(jdbc, "second_item_id")).contains("idx_consistency_pair_second_item");
    }

    @Test
    void immutablePairsHaveNoOptimisticUpdateOrGenericMutationSurface() {
        assertThat(Arrays.stream(ConsistencyPairRepository.class.getMethods()).map(Method::getName))
                .contains("create", "findByVersion", "findByVersionAndItem")
                .doesNotContain("update", "save", "delete", "findAll");
    }

    private boolean attemptCreate(CountDownLatch start, Catalogue catalogue) throws InterruptedException {
        start.await();
        try {
            pairs.create(pair(catalogue, "SAME", "0.50000"));
            return true;
        } catch (DataAccessException | ConstraintViolationException expected) {
            return false;
        }
    }

    private void assertInvalid(UUID versionId, UUID firstItemId, UUID secondItemId, String relation, String weight) {
        assertThatThrownBy(() -> new JdbcTemplate(dataSource)
                        .update("""
                        INSERT INTO minduel.consistency_pair
                            (id, assessment_version_id, first_item_id, second_item_id, relation, weight)
                        VALUES (?, ?, ?, ?, ?, CAST(? AS numeric))
                        """, UUID.randomUUID(), versionId, firstItemId, secondItemId, relation, weight))
                .isInstanceOfAny(DataAccessException.class, ConstraintViolationException.class);
    }

    private static String explain(JdbcTemplate jdbc, String column) {
        return String.join(
                "\n",
                jdbc.queryForList(
                        "EXPLAIN SELECT * FROM minduel.consistency_pair WHERE " + column
                                + "='00000000-0000-0000-0000-000000000001'::uuid",
                        String.class));
    }

    private Catalogue insertCatalogue() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        UUID versionId = UUID.randomUUID();
        jdbc.update(
                """
                INSERT INTO minduel.assessment_version
                    (id, semantic_version, lifecycle, expected_items, algorithm_version, content_hash, created_at)
                VALUES (?, ?, 'DRAFT', 100, 'affinity-v1', ?, ?)
                """,
                versionId,
                versionId.toString().substring(0, 30),
                "a".repeat(64),
                Timestamp.from(Instant.parse("2026-07-18T12:00:00Z")));
        UUID firstItemId = insertItem(jdbc, versionId, "first", 1);
        UUID secondItemId = insertItem(jdbc, versionId, "second", 2);
        return new Catalogue(versionId, firstItemId, secondItemId);
    }

    private static UUID insertItem(JdbcTemplate jdbc, UUID versionId, String stableKey, int ordinal) {
        UUID itemId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO minduel.assessment_item
                    (id, assessment_version_id, stable_key, ordinal, reverse_key, item_quality, lifecycle)
                VALUES (?, ?, ?, ?, false, 0.75000, 'DRAFT')
                """, itemId, versionId, stableKey, ordinal);
        return itemId;
    }

    private static ConsistencyPair pair(Catalogue catalogue, String relation, String weight) {
        return new ConsistencyPair(
                UUID.randomUUID(),
                catalogue.versionId(),
                catalogue.firstItemId(),
                catalogue.secondItemId(),
                relation,
                new BigDecimal(weight));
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

    private record Catalogue(UUID versionId, UUID firstItemId, UUID secondItemId) {}
}
