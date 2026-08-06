package com.minduel.assessment.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minduel.assessment.domain.AffinityDimension;
import com.minduel.assessment.domain.AffinityDimensionRepository;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import javax.sql.DataSource;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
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
@ContextConfiguration(classes = AffinityDimensionRepositoryTest.PersistenceTestConfiguration.class)
@Import(AffinityDimensionRepositoryAdapter.class)
@Testcontainers
public class AffinityDimensionRepositoryTest {
    private static final DockerImageName POSTGRES_18 = DockerImageName.parse(
                    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938")
            .asCompatibleSubstituteFor("postgres");

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer(POSTGRES_18)
            .withDatabaseName("minduel_affinity_dimension_repository")
            .withUsername("postgres")
            .withPassword("test-only");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        AssessmentRepositoryMigrations.migrate(postgres, migrationLocations());
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("spring.flyway.locations", AffinityDimensionRepositoryTest::migrationLocations);
    }

    @Autowired
    private AffinityDimensionRepositoryAdapter dimensions;

    @Autowired
    private DataSource dataSource;

    @BeforeEach
    void clearCommittedRows() {
        new JdbcTemplate(dataSource).execute("TRUNCATE TABLE minduel.affinity_dimension CASCADE");
    }

    @Test
    void insertsBoundaryIdentifiersAndReturnsDimensionsInStableNumericOrder() {
        AffinityDimension last = dimensions.create(dimension((short) 32, "reflection"));
        AffinityDimension first = dimensions.create(dimension((short) 1, "novelty"));

        assertThat(dimensions.findById((short) 1)).contains(first);
        assertThat(dimensions.findByStableKey("reflection")).contains(last);
        assertThat(dimensions.findAllOrdered())
                .extracting(AffinityDimension::id)
                .containsExactly((short) 1, (short) 32);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void identifierKeyAndVersionConstraintsAreEnforced() {
        assertInvalid((short) 0, "below_range", "group", "low", "high", 1);
        assertInvalid((short) 33, "above_range", "group", "low", "high", 1);
        assertInvalid((short) 1, " ", "group", "low", "high", 1);
        assertInvalid((short) 1, "valid", " ", "low", "high", 1);
        assertInvalid((short) 1, "valid", "group", " ", "high", 1);
        assertInvalid((short) 1, "valid", "group", "low", " ", 1);
        assertInvalid((short) 1, "valid", "group", "low", "high", 0);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void duplicateIdentifierAndStableKeyAreForbidden() {
        dimensions.create(dimension((short) 1, "novelty"));

        assertThatThrownBy(() -> dimensions.create(dimension((short) 1, "different")))
                .isInstanceOfAny(DataIntegrityViolationException.class, ConstraintViolationException.class);
        assertThatThrownBy(() -> dimensions.create(dimension((short) 2, "novelty")))
                .isInstanceOfAny(DataIntegrityViolationException.class, ConstraintViolationException.class);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentDuplicateStableKeyPermitsExactlyOneWinner() throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> attemptCreate(start, (short) 1));
            var second = executor.submit(() -> attemptCreate(start, (short) 2));
            start.countDown();

            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
    }

    @Test
    void stableKeyLookupUsesUniqueIndex() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("SET LOCAL enable_seqscan = off");
        String plan = String.join(
                "\n",
                jdbc.queryForList(
                        "EXPLAIN SELECT * FROM minduel.affinity_dimension WHERE stable_key='novelty'", String.class));

        assertThat(plan).contains("uq_affinity_dimension_stable_key");
    }

    @Test
    void immutableCatalogueHasNoOptimisticUpdateOrGenericMutationSurface() {
        assertThat(Arrays.stream(AffinityDimensionRepository.class.getMethods()).map(Method::getName))
                .contains("create", "findById", "findByStableKey", "findAllOrdered")
                .doesNotContain("update", "save", "delete", "findAll");
    }

    private boolean attemptCreate(CountDownLatch start, short id) throws InterruptedException {
        start.await();
        try {
            dimensions.create(dimension(id, "shared_key"));
            return true;
        } catch (DataIntegrityViolationException | ConstraintViolationException expected) {
            return false;
        }
    }

    private void assertInvalid(
            short id, String stableKey, String groupKey, String lowKey, String highKey, int version) {
        assertThatThrownBy(() ->
                        new JdbcTemplate(dataSource).update("""
                        INSERT INTO minduel.affinity_dimension
                            (id, stable_key, group_key, low_pole_key, high_pole_key, version)
                        VALUES (?, ?, ?, ?, ?, ?)
                        """, id, stableKey, groupKey, lowKey, highKey, version))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private static AffinityDimension dimension(short id, String stableKey) {
        return new AffinityDimension(id, stableKey, "conversation", "low." + stableKey, "high." + stableKey, 1);
    }

    private static String migrationLocations() {
        Path current = Path.of("").toAbsolutePath();
        while (current != null) {
            Path application = current.resolve("backend/application/src/main/resources/db/migration");
            if (Files.isDirectory(application)) {
                return location(application);
            }
            application = current.resolve("application/src/main/resources/db/migration");
            if (Files.isDirectory(application)) {
                return location(application);
            }
            current = current.getParent();
        }
        throw new IllegalStateException("Cannot locate foundation database migration");
    }

    private static String location(Path application) {
        return "filesystem:" + application.toAbsolutePath().toString().replace('\\', '/') + ",classpath:db/migration";
    }

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @EntityScan(basePackageClasses = AffinityDimensionEntity.class)
    @EnableJpaRepositories(basePackageClasses = SpringDataAffinityDimensionRepository.class)
    public static class PersistenceTestConfiguration {}
}
