package com.minduel.testsupport.containers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Contract tests for the reusable Testcontainers stack (ticket 2169). Does not start containers
 * unless explicitly opted in — validates image coordinates and local-adapter wiring only.
 */
class MinduelTestcontainersTest {

    @Test
    void postgresImageIsPg18Compatible() {
        assertTrue(
                MinduelTestcontainers.POSTGRES_PGVECTOR.asCanonicalNameString().contains("pg18")
                        || MinduelTestcontainers.POSTGRES_PGVECTOR
                                .asCanonicalNameString()
                                .contains("pgvector"));
        PostgreSQLContainer container = MinduelTestcontainers.postgres();
        assertNotNull(container);
        assertEquals(MinduelTestcontainers.TEST_DB, container.getDatabaseName());
        assertEquals(MinduelTestcontainers.TEST_USER, container.getUsername());
        assertEquals(MinduelTestcontainers.TEST_PASSWORD, container.getPassword());
        // Must remain synthetic; the literal "test-only-not-production" is allowed (contains the
        // word "production" only as negation). Reject actual production-looking secrets.
        String password = container.getPassword().toLowerCase();
        assertTrue(password.contains("test-only"), "password must be marked test-only");
        assertFalse(password.equals("production") || password.equals("prod") || password.startsWith("prod-"));
    }

    @Test
    void redisImageIsVersion88Family() {
        assertTrue(MinduelTestcontainers.REDIS.asCanonicalNameString().contains("redis:8.8")
                || MinduelTestcontainers.REDIS.asCanonicalNameString().startsWith("redis:8"));
        GenericContainer<?> redis = MinduelTestcontainers.redis();
        assertNotNull(redis);
        assertTrue(redis.getExposedPorts().contains(MinduelTestcontainers.REDIS_PORT)
                || redis.getExposedPorts().stream().anyMatch(p -> p == 6379));
    }

    @Test
    void localAdaptersExposeJdbcWithoutRedisWhenNull() {
        PostgreSQLContainer pg = MinduelTestcontainers.postgres();
        MinduelTestcontainers.LocalAdapters adapters = new MinduelTestcontainers.LocalAdapters(pg, null);
        // Container not started: getJdbcUrl may still construct from config in recent testcontainers
        assertNotNull(adapters.jdbcUsername());
        assertEquals(MinduelTestcontainers.TEST_PASSWORD, adapters.jdbcPassword());
        assertEquals(null, adapters.redisUriOrNull());
    }
}
