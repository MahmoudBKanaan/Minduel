package com.minduel.assessment.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minduel.assessment.domain.AffinityVector;
import com.minduel.assessment.domain.AffinityVectorRepository;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Arrays;
import java.util.Map;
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
@Import(AffinityVectorRepositoryAdapter.class)
@Testcontainers
class AffinityVectorRepositoryTest {
    private static final DockerImageName POSTGRES_18 = DockerImageName.parse(
                    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938")
            .asCompatibleSubstituteFor("postgres");

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer(POSTGRES_18)
            .withDatabaseName("minduel_affinity_vector_repository")
            .withUsername("postgres")
            .withPassword("test-only");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        AssessmentRepositoryMigrations.migrate(postgres, migrationLocations());
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("spring.flyway.locations", AffinityVectorRepositoryTest::migrationLocations);
    }

    @Autowired
    private AffinityVectorRepositoryAdapter vectors;

    @Autowired
    private DataSource dataSource;

    @Test
    void insertsAndFindsCurrentMatchingEnabledVector() {
        OwnerVersion ownerVersion = insertOwnerVersion();
        AffinityVector vector = vectors.create(vector(ownerVersion, UUID.randomUUID()));

        assertThat(vectors.findCurrentByAccount(ownerVersion.accountId()))
                .get()
                .extracting(AffinityVector::id)
                .isEqualTo(vector.id());
        assertThat(vectors.findCurrentMatchingEnabled())
                .extracting(AffinityVector::id)
                .contains(vector.id());
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void foreignKeyVectorConfidenceJsonAndTimestampConstraintsAreEnforced() {
        OwnerVersion ownerVersion = insertOwnerVersion();
        assertInvalid(UUID.randomUUID(), ownerVersion.versionId(), zeroVector(32), 32, "0.5", "{}");
        assertInvalid(ownerVersion.accountId(), UUID.randomUUID(), zeroVector(32), 32, "0.5", "{}");
        assertInvalid(ownerVersion.accountId(), ownerVersion.versionId(), zeroVector(31), 32, "0.5", "{}");
        assertInvalid(ownerVersion.accountId(), ownerVersion.versionId(), vectorWithFirst("1.1"), 32, "0.5", "{}");
        assertInvalid(ownerVersion.accountId(), ownerVersion.versionId(), zeroVector(32), 31, "0.5", "{}");
        assertInvalid(ownerVersion.accountId(), ownerVersion.versionId(), zeroVector(32), 32, "1.1", "{}");
        assertInvalid(ownerVersion.accountId(), ownerVersion.versionId(), zeroVector(32), 32, "0.5", "[]");
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void duplicateCurrentAccountVectorIsForbidden() {
        OwnerVersion ownerVersion = insertOwnerVersion();
        vectors.create(vector(ownerVersion, UUID.randomUUID()));

        assertThatThrownBy(() -> vectors.create(vector(ownerVersion, UUID.randomUUID())))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentCurrentVectorCreationPermitsExactlyOneWinner() throws Exception {
        OwnerVersion ownerVersion = insertOwnerVersion();
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> attemptCreate(start, ownerVersion));
            var second = executor.submit(() -> attemptCreate(start, ownerVersion));
            start.countDown();
            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentSupersessionPermitsExactlyOneWinnerAndAllowsReplacement() throws Exception {
        OwnerVersion ownerVersion = insertOwnerVersion();
        AffinityVector current = vectors.create(vector(ownerVersion, UUID.randomUUID()));
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> supersedeAfter(start, current));
            var second = executor.submit(() -> supersedeAfter(start, current));
            start.countDown();
            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }

        assertThat(vectors.findCurrentByAccount(ownerVersion.accountId())).isEmpty();
        assertThat(vectors.create(vector(ownerVersion, UUID.randomUUID()))).isNotNull();
    }

    @Test
    void primaryQueriesUseCurrentAndMatchingPartialIndexes() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("SET LOCAL enable_seqscan = off");
        String currentPlan = String.join(
                "\n",
                jdbc.queryForList(
                        "EXPLAIN SELECT * FROM minduel.affinity_vector "
                                + "WHERE account_id='00000000-0000-0000-0000-000000000001'::uuid AND superseded_at IS NULL",
                        String.class));
        String matchingPlan = String.join(
                "\n",
                jdbc.queryForList(
                        "EXPLAIN SELECT * FROM minduel.affinity_vector "
                                + "WHERE matching_enabled=true AND superseded_at IS NULL ORDER BY created_at DESC",
                        String.class));
        assertThat(currentPlan)
                .containsAnyOf("uq_affinity_vector_current_account", "idx_affinity_vector_matching_current");
        assertThat(matchingPlan).contains("idx_affinity_vector_matching_current");
    }

    @Test
    void repositoryExposesCurrentLifecycleCommandsInsteadOfGenericUpdates() {
        assertThat(Arrays.stream(AffinityVectorRepository.class.getMethods()).map(Method::getName))
                .contains("create", "findCurrentByAccount", "findCurrentMatchingEnabled", "supersedeCurrent")
                .doesNotContain("update", "save", "delete", "findAll");
    }

    private boolean attemptCreate(CountDownLatch start, OwnerVersion ownerVersion) throws InterruptedException {
        start.await();
        try {
            vectors.create(vector(ownerVersion, UUID.randomUUID()));
            return true;
        } catch (DataIntegrityViolationException expected) {
            return false;
        }
    }

    private boolean supersedeAfter(CountDownLatch start, AffinityVector current) throws InterruptedException {
        start.await();
        return vectors.supersedeCurrent(current.id(), current.accountId(), Instant.parse("2026-07-18T13:00:00Z"));
    }

    private void assertInvalid(
            UUID accountId,
            UUID versionId,
            String vector,
            int confidenceLength,
            String confidenceValue,
            String qualityFlags) {
        assertThatThrownBy(() -> new JdbcTemplate(dataSource)
                        .update(
                                """
                        INSERT INTO minduel.affinity_vector
                            (id, account_id, assessment_version_id, vector_version, algorithm_version,
                             values, confidence_values, quality_flags, matching_enabled, created_at)
                        VALUES (?, ?, ?, 'vector-v1', 'algorithm-v1', CAST(? AS vector),
                                ARRAY_FILL(CAST(? AS numeric), ARRAY[?]), CAST(? AS jsonb), true, ?)
                        """,
                                UUID.randomUUID(),
                                accountId,
                                versionId,
                                vector,
                                confidenceValue,
                                confidenceLength,
                                qualityFlags,
                                Timestamp.from(Instant.parse("2026-07-18T12:00:00Z"))))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private OwnerVersion insertOwnerVersion() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        UUID accountId = UUID.randomUUID();
        jdbc.update("INSERT INTO minduel.account (id, status) VALUES (?, 'ACTIVE')", accountId);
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
        return new OwnerVersion(accountId, versionId);
    }

    private static AffinityVector vector(OwnerVersion ownerVersion, UUID id) {
        float[] values = new float[32];
        values[0] = -1;
        values[31] = 1;
        BigDecimal[] confidence = new BigDecimal[32];
        Arrays.fill(confidence, new BigDecimal("0.500000"));
        return new AffinityVector(
                id,
                ownerVersion.accountId(),
                ownerVersion.versionId(),
                "vector-v1",
                "algorithm-v1",
                values,
                confidence,
                Map.of("quality", "PASS"),
                true,
                Instant.parse("2026-07-18T12:00:00Z"),
                null);
    }

    private static String zeroVector(int dimensions) {
        String[] values = new String[dimensions];
        Arrays.fill(values, "0");
        return "[" + String.join(",", values) + "]";
    }

    private static String vectorWithFirst(String first) {
        String vector = zeroVector(32);
        return "[" + first + vector.substring(2);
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

    private record OwnerVersion(UUID accountId, UUID versionId) {}
}
