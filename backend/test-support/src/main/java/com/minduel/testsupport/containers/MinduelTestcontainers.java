package com.minduel.testsupport.containers;

import java.time.Duration;
import java.util.Objects;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Reusable Testcontainers stack for Minduel integration tests (ticket 2169).
 *
 * <p>PostgreSQL 18.4 / pgvector and Redis 8.8 with local/test-only credentials. Images align with
 * {@code minduel/config/versions.yaml}. Callers may use the static helpers or embed the nested
 * JUnit {@code @Container} definitions.
 *
 * <p>Credentials are synthetic ({@code test-only}) and must never match production secrets.
 */
public final class MinduelTestcontainers {
    /** pgvector image for PostgreSQL 18 (versions.yaml: postgresql 18.4, pgvector 0.8.1-pg18-trixie). */
    public static final DockerImageName POSTGRES_PGVECTOR =
            DockerImageName.parse("pgvector/pgvector:0.8.1-pg18-trixie").asCompatibleSubstituteFor("postgres");

    /** Redis 8.8 (versions.yaml). */
    public static final DockerImageName REDIS = DockerImageName.parse("redis:8.8");

    public static final String TEST_DB = "minduel_test";
    public static final String TEST_USER = "minduel_test";
    public static final String TEST_PASSWORD = "test-only-not-production";
    public static final int REDIS_PORT = 6379;

    private MinduelTestcontainers() {}

    /** New PostgreSQL+pgvector container (not started). */
    public static PostgreSQLContainer postgres() {
        // Testcontainers PostgreSQL module is non-generic in current baseline.
        return new PostgreSQLContainer(POSTGRES_PGVECTOR)
                .withDatabaseName(TEST_DB)
                .withUsername(TEST_USER)
                .withPassword(TEST_PASSWORD)
                .withStartupTimeout(Duration.ofMinutes(3));
    }

    /** New Redis 8.8 container (not started). */
    @SuppressWarnings("resource")
    public static GenericContainer<?> redis() {
        return new GenericContainer<>(REDIS)
                .withExposedPorts(REDIS_PORT)
                .withCommand("redis-server", "--save", "", "--appendonly", "no")
                .withStartupTimeout(Duration.ofMinutes(2));
    }

    public static String redisUri(GenericContainer<?> redis) {
        Objects.requireNonNull(redis, "redis");
        return "redis://" + redis.getHost() + ":" + redis.getMappedPort(REDIS_PORT);
    }

    /**
     * Local adapter settings for Spring tests: wire JDBC + Redis after containers start.
     *
     * @param postgres started postgres container
     * @param redis started redis container (nullable if Redis not required)
     */
    public record LocalAdapters(PostgreSQLContainer postgres, GenericContainer<?> redis) {
        public LocalAdapters {
            Objects.requireNonNull(postgres, "postgres");
        }

        public String jdbcUrl() {
            return postgres.getJdbcUrl();
        }

        public String jdbcUsername() {
            return postgres.getUsername();
        }

        public String jdbcPassword() {
            return postgres.getPassword();
        }

        public String redisUriOrNull() {
            return redis == null ? null : MinduelTestcontainers.redisUri(redis);
        }
    }

    /**
     * JUnit 5 style shared definitions. Prefer per-class containers when isolation is required.
     *
     * <pre>
     * &#64;Testcontainers
     * class ExampleIT {
     *   &#64;Container static PostgreSQLContainer PG = MinduelTestcontainers.postgres();
     *   &#64;Container static GenericContainer&lt;?&gt; REDIS = MinduelTestcontainers.redis();
     * }
     * </pre>
     */
    public static final class Shared {
        @Container
        public static final PostgreSQLContainer POSTGRES = postgres();

        @Container
        public static final GenericContainer<?> REDIS = redis();

        private Shared() {}
    }
}
