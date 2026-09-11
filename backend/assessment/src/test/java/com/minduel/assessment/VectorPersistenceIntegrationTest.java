package com.minduel.assessment;

import static org.assertj.core.api.Assertions.assertThat;

import com.minduel.assessment.application.VectorVersionService;
import com.minduel.assessment.application.VectorVersionService.PublishCommand;
import com.minduel.assessment.application.VectorVersionService.PublishResult;
import com.minduel.assessment.domain.AffinityConfidence32;
import com.minduel.assessment.domain.AffinityVector;
import com.minduel.assessment.domain.AffinityVector32;
import com.minduel.assessment.domain.VectorPrecision;
import com.minduel.assessment.infrastructure.persistence.AffinityDimensionRepositoryTest;
import com.minduel.assessment.infrastructure.persistence.AffinityVectorRepositoryAdapter;
import com.minduel.assessment.infrastructure.persistence.AssessmentRepositoryMigrations;
import com.minduel.assessment.infrastructure.persistence.PgVectorMapper;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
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

/**
 * Persistence integration: pgvector round-trip at six-decimal HALF_EVEN precision and immutable
 * vector version history (KB §10.4 / PRIV-004).
 */
@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=validate")
@ContextConfiguration(classes = AffinityDimensionRepositoryTest.PersistenceTestConfiguration.class)
@Import(AffinityVectorRepositoryAdapter.class)
@Testcontainers
class VectorPersistenceIntegrationTest {
    private static final Instant NOW = Instant.parse("2026-07-30T12:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private static final DockerImageName POSTGRES_18 = DockerImageName.parse(
                    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938")
            .asCompatibleSubstituteFor("postgres");

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer(POSTGRES_18)
            .withDatabaseName("minduel_vector_persistence_it")
            .withUsername("postgres")
            .withPassword("test-only");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        AssessmentRepositoryMigrations.migrate(postgres, migrationLocations());
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("spring.flyway.locations", VectorPersistenceIntegrationTest::migrationLocations);
    }

    @Autowired
    private AffinityVectorRepositoryAdapter vectors;

    @Autowired
    private DataSource dataSource;

    private VectorVersionService versionService;
    private JdbcTemplate jdbc;

    @BeforeEach
    void setUp() {
        versionService = new VectorVersionService(vectors, CLOCK);
        jdbc = new JdbcTemplate(dataSource);
    }

    @Test
    void pgvectorRoundTripPreservesSixDecimalHalfEvenValues() {
        OwnerVersion owner = insertOwnerVersion();
        AffinityVector32 original = AffinityVector32.of(sampleValues());
        float[] bound = PgVectorMapper.toFloatArray(original);
        String literal = PgVectorMapper.toPgVectorLiteral(original);

        AffinityVector stored = vectors.create(new AffinityVector(
                UUID.randomUUID(),
                owner.accountId(),
                owner.versionId(),
                "v1-it",
                "affinity-v1",
                bound,
                AffinityConfidence32.ones().toArray(),
                Map.of("source", "pgvector-roundtrip"),
                true,
                NOW,
                null));

        AffinityVector loaded = vectors.findCurrentByAccount(owner.accountId()).orElseThrow();
        assertThat(loaded.id()).isEqualTo(stored.id());

        AffinityVector32 restored = PgVectorMapper.toAffinityVector32(loaded.values());
        for (int d = 1; d <= 32; d++) {
            assertThat(restored.valueAt(d)).isEqualByComparingTo(original.valueAt(d));
            assertThat(restored.valueAt(d).scale()).isEqualTo(VectorPrecision.PERSISTED_SCALE);
        }

        String dbLiteral = jdbc.queryForObject(
                "SELECT values::text FROM minduel.affinity_vector WHERE id = ?", String.class, stored.id());
        assertThat(dbLiteral).isNotBlank();
        AffinityVector32 fromDbLiteral = PgVectorMapper.fromPgVectorLiteralToVector(normalizeVectorText(dbLiteral));
        assertThat(fromDbLiteral.valueAt(1)).isEqualByComparingTo(original.valueAt(1));
        assertThat(fromDbLiteral.valueAt(32)).isEqualByComparingTo(original.valueAt(32));
        assertThat(literal).startsWith("[").endsWith("]");
        assertThat(literal.split(",")).hasSize(32);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void immutableVersionHistoryKeepsHistoricalValuesAfterSupersede() {
        OwnerVersion owner = insertOwnerVersion();
        AffinityVector32 firstValues = AffinityVector32.of(fill(new BigDecimal("0.250000")));
        PublishResult first = versionService.publish(new PublishCommand(
                owner.accountId(),
                owner.versionId(),
                "v1-hist-1",
                "affinity-v1",
                firstValues,
                AffinityConfidence32.ones(),
                Map.of("gen", "1"),
                true));
        UUID historicalId = first.current().id();
        float[] historicalSnapshot = Arrays.copyOf(first.current().values(), 32);

        AffinityVector32 secondValues = AffinityVector32.of(fill(new BigDecimal("-0.500000")));
        PublishResult second = versionService.publish(new PublishCommand(
                owner.accountId(),
                owner.versionId(),
                "v1-hist-2",
                "affinity-v1",
                secondValues,
                AffinityConfidence32.ones(),
                Map.of("gen", "2"),
                false));

        assertThat(second.supersededPrior()).isTrue();
        assertThat(second.supersededVectorId()).contains(historicalId);
        assertThat(second.current().id()).isNotEqualTo(historicalId);
        assertThat(second.current().supersededAt()).isNull();
        assertThat(second.current().matchingEnabled()).isFalse();

        AffinityVector historical = versionService.findById(historicalId).orElseThrow();
        assertThat(historical.supersededAt()).isEqualTo(NOW);
        assertThat(historical.values()).containsExactly(historicalSnapshot);
        assertThat(historical.matchingEnabled()).isFalse();

        Float firstDim = jdbc.queryForObject(
                "SELECT (values::real[])[1] FROM minduel.affinity_vector WHERE id = ?", Float.class, historicalId);
        assertThat(firstDim).isEqualTo(0.25f);

        AffinityVector current = versionService.findCurrent(owner.accountId()).orElseThrow();
        assertThat(current.id()).isEqualTo(second.current().id());
        assertThat(PgVectorMapper.toAffinityVector32(current.values()).valueAt(1))
                .isEqualByComparingTo(new BigDecimal("-0.500000"));

        long count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM minduel.affinity_vector WHERE account_id = ?", Long.class, owner.accountId());
        assertThat(count).isEqualTo(2L);
        long currentCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM minduel.affinity_vector " + "WHERE account_id = ? AND superseded_at IS NULL",
                Long.class,
                owner.accountId());
        assertThat(currentCount).isEqualTo(1L);
    }

    @Test
    void mapperAndRepositoryAgreeOnBoundaryComponents() {
        OwnerVersion owner = insertOwnerVersion();
        List<BigDecimal> values = fill(BigDecimal.ZERO);
        values.set(0, BigDecimal.ONE.negate());
        values.set(31, BigDecimal.ONE);
        AffinityVector32 original = AffinityVector32.of(values);
        AffinityVector stored = vectors.create(new AffinityVector(
                UUID.randomUUID(),
                owner.accountId(),
                owner.versionId(),
                "v1-bounds",
                "affinity-v1",
                PgVectorMapper.toFloatArray(original),
                AffinityConfidence32.zeros().toArray(),
                Map.of(),
                true,
                NOW,
                null));
        AffinityVector loaded = vectors.findById(stored.id()).orElseThrow();
        assertThat(loaded.values()[0]).isEqualTo(-1.0f);
        assertThat(loaded.values()[31]).isEqualTo(1.0f);
        assertThat(PgVectorMapper.toAffinityVector32(loaded.values()).valueAt(1))
                .isEqualByComparingTo(BigDecimal.ONE.negate().setScale(6));
        assertThat(PgVectorMapper.toAffinityVector32(loaded.values()).valueAt(32))
                .isEqualByComparingTo(BigDecimal.ONE.setScale(6));
    }

    private OwnerVersion insertOwnerVersion() {
        UUID accountId = UUID.randomUUID();
        jdbc.update("INSERT INTO minduel.account (id, status) VALUES (?, 'ACTIVE')", accountId);
        UUID versionId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO minduel.assessment_version
                    (id, semantic_version, lifecycle, expected_items, algorithm_version, content_hash, created_at)
                VALUES (?, ?, 'DRAFT', 100, 'affinity-v1', ?, ?)
                """, versionId, versionId.toString().substring(0, 30), "b".repeat(64), Timestamp.from(NOW));
        return new OwnerVersion(accountId, versionId);
    }

    private static List<BigDecimal> sampleValues() {
        List<BigDecimal> values = fill(BigDecimal.ZERO);
        values.set(0, new BigDecimal("0.250000"));
        values.set(1, new BigDecimal("-0.500000"));
        values.set(15, new BigDecimal("0.125000"));
        values.set(31, new BigDecimal("1.000000"));
        return values;
    }

    private static List<BigDecimal> fill(BigDecimal value) {
        List<BigDecimal> list = new ArrayList<>(32);
        for (int i = 0; i < 32; i++) {
            list.add(value);
        }
        return list;
    }

    private static String normalizeVectorText(String raw) {
        String t = raw.strip();
        if (!t.startsWith("[")) {
            t = "[" + t + "]";
        }
        return t;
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

    private record OwnerVersion(UUID accountId, UUID versionId) {}
}
