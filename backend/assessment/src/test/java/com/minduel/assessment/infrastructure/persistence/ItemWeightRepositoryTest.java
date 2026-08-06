package com.minduel.assessment.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minduel.assessment.domain.ItemWeight;
import com.minduel.assessment.domain.ItemWeightRepository;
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
@Import(ItemWeightRepositoryAdapter.class)
@Testcontainers
class ItemWeightRepositoryTest {
    private static final DockerImageName POSTGRES_18 = DockerImageName.parse(
                    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938")
            .asCompatibleSubstituteFor("postgres");

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer(POSTGRES_18)
            .withDatabaseName("minduel_item_weight_repository")
            .withUsername("postgres")
            .withPassword("test-only");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        AssessmentRepositoryMigrations.migrate(postgres, migrationLocations());
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("spring.flyway.locations", ItemWeightRepositoryTest::migrationLocations);
    }

    @Autowired
    private ItemWeightRepositoryAdapter weights;

    @Autowired
    private DataSource dataSource;

    @Test
    void insertsBoundaryWeightsAndReturnsThemInDimensionOrder() {
        UUID itemId = insertCatalogue();
        ItemWeight last = weights.create(weight(itemId, (short) 32, "1.000000"));
        ItemWeight first = weights.create(weight(itemId, (short) 1, "-1.000000"));

        assertThat(weights.countByItem(itemId)).isEqualTo(2);
        assertThat(weights.findByItemOrdered(itemId))
                .extracting(ItemWeight::dimensionId)
                .containsExactly(first.dimensionId(), last.dimensionId());
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void itemDimensionAndWeightConstraintsAreEnforced() {
        UUID itemId = insertCatalogue();
        assertInvalid(UUID.randomUUID(), (short) 1, "0.5");
        assertInvalid(itemId, (short) 0, "0.5");
        assertInvalid(itemId, (short) 33, "0.5");
        assertInvalid(itemId, (short) 1, "-1.000001");
        assertInvalid(itemId, (short) 1, "1.000001");
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void duplicateItemDimensionIsForbidden() {
        UUID itemId = insertCatalogue();
        weights.create(weight(itemId, (short) 1, "0.500000"));

        assertThatThrownBy(() -> weights.create(weight(itemId, (short) 1, "-0.500000")))
                .isInstanceOfAny(DataAccessException.class, ConstraintViolationException.class);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentDuplicateItemDimensionPermitsExactlyOneWinner() throws Exception {
        UUID itemId = insertCatalogue();
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> attemptCreate(start, itemId));
            var second = executor.submit(() -> attemptCreate(start, itemId));
            start.countDown();
            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void publicationRequiresExactlyThirtyTwoWeightsPerExistingItem() {
        UUID itemId = insertCatalogue();
        UUID versionId = versionFor(itemId);
        UUID approver = insertAccount();
        for (short dimension = 1; dimension <= 31; dimension++) {
            weights.create(weight(itemId, dimension, "0.250000"));
        }

        assertThatThrownBy(() -> activate(versionId, approver))
                .isInstanceOfAny(DataAccessException.class, ConstraintViolationException.class);
        weights.create(weight(itemId, (short) 32, "0.250000"));
        assertThat(activate(versionId, approver)).isEqualTo(1);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void publishedWeightsCannotBeChangedOrDeleted() {
        UUID itemId = insertCatalogue();
        UUID versionId = versionFor(itemId);
        UUID approver = insertAccount();
        for (short dimension = 1; dimension <= 32; dimension++) {
            weights.create(weight(itemId, dimension, "0.250000"));
        }
        activate(versionId, approver);
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);

        assertThatThrownBy(() -> jdbc.update(
                        "UPDATE minduel.item_weight SET weight=0.5 " + "WHERE assessment_item_id=? AND dimension_id=1",
                        itemId))
                .isInstanceOfAny(DataAccessException.class, ConstraintViolationException.class);
        assertThatThrownBy(() -> jdbc.update(
                        "DELETE FROM minduel.item_weight WHERE assessment_item_id=? AND dimension_id=1", itemId))
                .isInstanceOfAny(DataAccessException.class, ConstraintViolationException.class);
    }

    @Test
    void itemDimensionLookupUsesCompositePrimaryKeyIndex() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("SET LOCAL enable_seqscan = off");
        String plan = String.join(
                "\n",
                jdbc.queryForList(
                        "EXPLAIN SELECT * FROM minduel.item_weight "
                                + "WHERE assessment_item_id='00000000-0000-0000-0000-000000000001'::uuid ORDER BY dimension_id",
                        String.class));
        assertThat(plan).contains("pk_item_weight");
    }

    @Test
    void immutableWeightsHaveNoOptimisticUpdateOrGenericMutationSurface() {
        assertThat(Arrays.stream(ItemWeightRepository.class.getMethods()).map(Method::getName))
                .contains("create", "findByItemOrdered", "countByItem")
                .doesNotContain("update", "save", "delete", "findAll");
    }

    private boolean attemptCreate(CountDownLatch start, UUID itemId) throws InterruptedException {
        start.await();
        try {
            weights.create(weight(itemId, (short) 1, "0.500000"));
            return true;
        } catch (DataAccessException | ConstraintViolationException expected) {
            return false;
        }
    }

    private void assertInvalid(UUID itemId, short dimensionId, String value) {
        assertThatThrownBy(() -> new JdbcTemplate(dataSource).update("""
                        INSERT INTO minduel.item_weight (assessment_item_id, dimension_id, weight)
                        VALUES (?, ?, CAST(? AS numeric))
                        """, itemId, dimensionId, value))
                .isInstanceOfAny(DataAccessException.class, ConstraintViolationException.class);
    }

    private int activate(UUID versionId, UUID approver) {
        return new JdbcTemplate(dataSource)
                .update("""
                UPDATE minduel.assessment_version
                   SET lifecycle='ACTIVE', approved_by=?, published_at=?
                 WHERE id=? AND lifecycle='DRAFT'
                """, approver, Timestamp.from(Instant.parse("2026-07-18T13:00:00Z")), versionId);
    }

    private UUID versionFor(UUID itemId) {
        return new JdbcTemplate(dataSource)
                .queryForObject(
                        "SELECT assessment_version_id FROM minduel.assessment_item WHERE id=?", UUID.class, itemId);
    }

    private UUID insertCatalogue() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        for (short dimension = 1; dimension <= 32; dimension++) {
            jdbc.update("""
                    INSERT INTO minduel.affinity_dimension
                        (id, stable_key, group_key, low_pole_key, high_pole_key, version)
                    VALUES (?, ?, 'conversation', ?, ?, 1)
                    ON CONFLICT (id) DO NOTHING
                    """, dimension, "dimension-" + dimension, "low-" + dimension, "high-" + dimension);
        }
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
        UUID itemId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO minduel.assessment_item
                    (id, assessment_version_id, stable_key, ordinal, reverse_key, item_quality, lifecycle)
                VALUES (?, ?, 'item-001', 1, false, 0.75000, 'DRAFT')
                """, itemId, versionId);
        return itemId;
    }

    private UUID insertAccount() {
        UUID id = UUID.randomUUID();
        new JdbcTemplate(dataSource).update("INSERT INTO minduel.account (id, status) VALUES (?, 'ACTIVE')", id);
        return id;
    }

    private static ItemWeight weight(UUID itemId, short dimensionId, String value) {
        return new ItemWeight(itemId, dimensionId, new BigDecimal(value));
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
