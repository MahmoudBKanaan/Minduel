package com.minduel.assessment.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minduel.assessment.domain.AssessmentItem;
import com.minduel.assessment.domain.AssessmentItemRepository;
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
@ContextConfiguration(classes = AffinityDimensionRepositoryTest.PersistenceTestConfiguration.class)
@Import(AssessmentItemRepositoryAdapter.class)
@Testcontainers
class AssessmentItemRepositoryTest {
    private static final DockerImageName POSTGRES_18 = DockerImageName.parse(
                    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938")
            .asCompatibleSubstituteFor("postgres");

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer(POSTGRES_18)
            .withDatabaseName("minduel_assessment_item_repository")
            .withUsername("postgres")
            .withPassword("test-only");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        AssessmentRepositoryMigrations.migrate(postgres, migrationLocations());
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("spring.flyway.locations", AssessmentItemRepositoryTest::migrationLocations);
    }

    @Autowired
    private AssessmentItemRepositoryAdapter items;

    @Autowired
    private DataSource dataSource;

    @Test
    void insertsBoundaryOrdinalsAndReturnsItemsInOrdinalOrder() {
        UUID versionId = insertAssessmentVersion();
        AssessmentItem last = items.create(item(UUID.randomUUID(), versionId, "item-100", 100));
        AssessmentItem first = items.create(item(UUID.randomUUID(), versionId, "item-001", 1));

        assertThat(items.findByVersionAndStableKey(versionId, "item-100")).contains(last);
        assertThat(items.findByVersionOrdered(versionId))
                .extracting(AssessmentItem::id)
                .containsExactly(first.id(), last.id());
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void ownerOrdinalQualityStableKeyAndLifecycleConstraintsAreEnforced() {
        UUID versionId = insertAssessmentVersion();
        assertInvalid(UUID.randomUUID(), "item", 1, "0.5", "DRAFT");
        assertInvalid(versionId, "item", 0, "0.5", "DRAFT");
        assertInvalid(versionId, "item", 101, "0.5", "DRAFT");
        assertInvalid(versionId, " ", 1, "0.5", "DRAFT");
        assertInvalid(versionId, "item", 1, "-0.1", "DRAFT");
        assertInvalid(versionId, "item", 1, "1.1", "DRAFT");
        assertInvalid(versionId, "item", 1, "0.5", "UNKNOWN");
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void duplicateVersionStableKeyAndOrdinalAreForbidden() {
        UUID versionId = insertAssessmentVersion();
        items.create(item(UUID.randomUUID(), versionId, "item-001", 1));

        assertThatThrownBy(() -> items.create(item(UUID.randomUUID(), versionId, "item-001", 2)))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> items.create(item(UUID.randomUUID(), versionId, "item-002", 1)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentDuplicateVersionOrdinalPermitsExactlyOneWinner() throws Exception {
        UUID versionId = insertAssessmentVersion();
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> attemptCreate(start, versionId, "first"));
            var second = executor.submit(() -> attemptCreate(start, versionId, "second"));
            start.countDown();
            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
    }

    @Test
    void versionOrdinalQueryUsesUniqueIndex() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("SET LOCAL enable_seqscan = off");
        String plan = String.join(
                "\n",
                jdbc.queryForList(
                        "EXPLAIN SELECT * FROM minduel.assessment_item "
                                + "WHERE assessment_version_id='00000000-0000-0000-0000-000000000001'::uuid ORDER BY ordinal",
                        String.class));
        assertThat(plan).contains("uq_assessment_item_version_ordinal");
    }

    @Test
    void immutableItemsHaveNoOptimisticUpdateOrGenericMutationSurface() {
        assertThat(Arrays.stream(AssessmentItemRepository.class.getMethods()).map(Method::getName))
                .contains("create", "findByVersionAndStableKey", "findByVersionOrdered")
                .doesNotContain("update", "save", "delete", "findAll");
    }

    private boolean attemptCreate(CountDownLatch start, UUID versionId, String stableKey) throws InterruptedException {
        start.await();
        try {
            items.create(item(UUID.randomUUID(), versionId, stableKey, 1));
            return true;
        } catch (DataIntegrityViolationException expected) {
            return false;
        }
    }

    private void assertInvalid(UUID versionId, String stableKey, int ordinal, String quality, String lifecycle) {
        assertThatThrownBy(() -> new JdbcTemplate(dataSource)
                        .update("""
                        INSERT INTO minduel.assessment_item
                            (id, assessment_version_id, stable_key, ordinal, reverse_key, item_quality, lifecycle)
                        VALUES (?, ?, ?, ?, false, CAST(? AS numeric), ?)
                        """, UUID.randomUUID(), versionId, stableKey, ordinal, quality, lifecycle))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private UUID insertAssessmentVersion() {
        UUID id = UUID.randomUUID();
        new JdbcTemplate(dataSource)
                .update(
                        """
                INSERT INTO minduel.assessment_version
                    (id, semantic_version, lifecycle, expected_items, algorithm_version, content_hash, created_at)
                VALUES (?, ?, 'DRAFT', 100, 'affinity-v1', ?, ?)
                """,
                        id,
                        id.toString().substring(0, 30),
                        "a".repeat(64),
                        Timestamp.from(Instant.parse("2026-07-18T12:00:00Z")));
        return id;
    }

    private static AssessmentItem item(UUID id, UUID versionId, String stableKey, int ordinal) {
        return AssessmentItem.metadata(id, versionId, stableKey, ordinal, false, new BigDecimal("0.75000"), "DRAFT");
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
