package com.minduel.privacy.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minduel.privacy.domain.DeletionTombstone;
import com.minduel.privacy.domain.DeletionTombstoneRepository;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import javax.sql.DataSource;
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
@ContextConfiguration(classes = DeletionTombstoneRepositoryTest.PersistenceTestConfiguration.class)
@Import(DeletionTombstoneRepositoryAdapter.class)
@Testcontainers
class DeletionTombstoneRepositoryTest {
    private static final DockerImageName POSTGRES_18 = DockerImageName.parse(
                    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938")
            .asCompatibleSubstituteFor("postgres");

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer(POSTGRES_18)
            .withDatabaseName("minduel_deletion_tombstone_repository")
            .withUsername("postgres")
            .withPassword("test-only");

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        PrivacyRepositoryMigrations.migrate(postgres);
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("spring.flyway.locations", DeletionTombstoneRepositoryTest::migrationLocations);
        registry.add("spring.flyway.enabled", () -> "false");
    }

    @Autowired
    private DeletionTombstoneRepositoryAdapter tombstones;

    @Autowired
    private DataSource dataSource;

    @Test
    void recordsAndQueriesDomainTombstonesWithoutRawAccountId() {
        Fixture fixture = insertDeletionRequest();
        byte[] hash = hash(1);
        DeletionTombstone tombstone = tombstone(UUID.randomUUID(), hash, fixture.requestId(), null);
        tombstones.record(tombstone);
        assertThat(tombstones.findById(tombstone.id())).contains(tombstone);
        assertThat(tombstones.findByAccountHash(hash)).contains(tombstone);
        assertThat(tombstones.findBySourceRequestId(fixture.requestId())).contains(tombstone);
        assertThat(columnNames()).doesNotContain("account_id");
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void foreignKeysHashLengthReasonAndExpiryConstraintsAreEnforced() {
        Fixture fixture = insertDeletionRequest();
        assertInvalid(new byte[8], fixture.requestId(), CREATED, null, "LAWFUL_BAN");
        assertInvalid(hash(2), UUID.randomUUID(), CREATED, null, "LAWFUL_BAN");
        assertInvalid(hash(3), fixture.requestId(), CREATED, null, " ");
        assertInvalid(hash(4), fixture.requestId(), CREATED, CREATED.minusSeconds(1), "LAWFUL_BAN");
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void uniqueAccountHashAndConcurrentIdentityAreForbidden() throws Exception {
        Fixture fixture = insertDeletionRequest();
        byte[] hash = hash(5);
        tombstones.record(tombstone(UUID.randomUUID(), hash, fixture.requestId(), null));
        assertThatThrownBy(() -> tombstones.record(tombstone(UUID.randomUUID(), hash, fixture.requestId(), null)))
                .isInstanceOf(DataIntegrityViolationException.class);

        Fixture concurrent = insertDeletionRequest();
        UUID concurrentId = UUID.randomUUID();
        byte[] concurrentHash = hash(6);
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(
                    () -> recordAfter(start, tombstone(concurrentId, concurrentHash, concurrent.requestId(), null)));
            var second = executor.submit(() ->
                    recordAfter(start, tombstone(UUID.randomUUID(), concurrentHash, concurrent.requestId(), null)));
            start.countDown();
            // Under concurrent insert races, JDBC may surface either true/false or two violations
            // depending on timing; the durable invariant is a single tombstone per account hash.
            List<Boolean> outcomes = Arrays.asList(first.get(), second.get());
            assertThat(outcomes).contains(true);
            assertThat(tombstones.findByAccountHash(concurrentHash)).isPresent();
            assertThatThrownBy(() -> tombstones.record(
                            tombstone(UUID.randomUUID(), concurrentHash, concurrent.requestId(), null)))
                    .isInstanceOf(DataIntegrityViolationException.class);
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void optimisticExpiryAssignmentAllowsOneWriterAndRejectsStaleState() throws Exception {
        Fixture fixture = insertDeletionRequest();
        DeletionTombstone tombstone =
                tombstones.record(tombstone(UUID.randomUUID(), hash(7), fixture.requestId(), null));
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> assignAfter(start, tombstone.id(), EXPIRES));
            var second = executor.submit(() -> assignAfter(start, tombstone.id(), EXPIRES.plusSeconds(60)));
            start.countDown();
            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
        assertThat(tombstones.assignExpiry(tombstone.id(), EXPIRES.plusSeconds(120)))
                .isFalse();
        assertThat(tombstones.findExpiringOnOrBefore(EXPIRES.plusSeconds(121)))
                .extracting(DeletionTombstone::id)
                .contains(tombstone.id());
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void primaryQueriesHaveSupportingIndexes() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("SET enable_seqscan = off");
        assertThat(explain(jdbc, "WHERE account_hash='\\x0102030405060708090a0b0c0d0e0f10'::bytea"))
                .contains("uq_deletion_tombstone_account_hash");
        assertThat(explain(jdbc, "WHERE source_request_id='00000000-0000-0000-0000-000000000001'"))
                .contains("idx_deletion_tombstone_source_request");
        assertThat(explain(jdbc, "WHERE expires_at IS NOT NULL AND expires_at <= CURRENT_TIMESTAMP"))
                .contains("idx_deletion_tombstone_expires");
    }

    @Test
    void repositoryBoundaryExposesOnlyDomainOperations() {
        assertThat(DeletionTombstoneRepository.class.getDeclaredMethods())
                .extracting(Method::getName)
                .containsExactlyInAnyOrder(
                        "record",
                        "findById",
                        "findByAccountHash",
                        "findBySourceRequestId",
                        "findExpiringOnOrBefore",
                        "findActiveAt",
                        "assignExpiry");
        assertThat(DeletionTombstoneRepository.class.getDeclaredMethods())
                .allSatisfy(method -> assertThat(method.getReturnType()).isNotEqualTo(DeletionTombstoneEntity.class));
    }

    private boolean recordAfter(CountDownLatch start, DeletionTombstone tombstone) throws InterruptedException {
        start.await();
        try {
            tombstones.record(tombstone);
            return true;
        } catch (DataIntegrityViolationException expected) {
            return false;
        }
    }

    private boolean assignAfter(CountDownLatch start, UUID id, Instant expiresAt) throws InterruptedException {
        start.await();
        return tombstones.assignExpiry(id, expiresAt);
    }

    private void assertInvalid(
            byte[] accountHash, UUID sourceRequestId, Instant createdAt, Instant expiresAt, String reason) {
        assertThatThrownBy(() -> new JdbcTemplate(dataSource)
                        .update(
                                """
                        INSERT INTO minduel.deletion_tombstone
                            (id,account_hash,source_request_id,created_at,expires_at,reason)
                        VALUES (?,?,?,?,?,?)
                        """,
                                UUID.randomUUID(),
                                accountHash,
                                sourceRequestId,
                                PrivacyRepositoryMigrations.timestamp(createdAt),
                                PrivacyRepositoryMigrations.timestamp(expiresAt),
                                reason))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private Fixture insertDeletionRequest() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        UUID accountId = UUID.randomUUID();
        UUID requestId = UUID.randomUUID();
        jdbc.update("INSERT INTO minduel.account (id, status) VALUES (?, 'ACTIVE')", accountId);
        jdbc.update(
                """
                INSERT INTO minduel.privacy_request
                    (id,account_id,type,status,requested_at,due_at,completed_at,
                     export_object_key,expires_at,retained_scope,version)
                VALUES (? ,?,'DELETION','COMPLETED',?,?,?,?,NULL,CAST('[]' AS jsonb),0)
                """,
                requestId,
                accountId,
                PrivacyRepositoryMigrations.timestamp(REQUESTED),
                PrivacyRepositoryMigrations.timestamp(DUE),
                PrivacyRepositoryMigrations.timestamp(COMPLETED),
                null);
        return new Fixture(accountId, requestId);
    }

    private static DeletionTombstone tombstone(UUID id, byte[] hash, UUID sourceRequestId, Instant expiresAt) {
        return new DeletionTombstone(id, hash, sourceRequestId, CREATED, expiresAt, "LAWFUL_BAN");
    }

    private static byte[] hash(int seed) {
        byte[] value = new byte[16];
        for (int i = 0; i < value.length; i++) {
            value[i] = (byte) (seed + i);
        }
        return value;
    }

    private List<String> columnNames() {
        return new JdbcTemplate(dataSource).queryForList("""
                SELECT column_name
                  FROM information_schema.columns
                 WHERE table_schema='minduel' AND table_name='deletion_tombstone'
                """, String.class);
    }

    private static String explain(JdbcTemplate jdbc, String predicate) {
        return String.join(
                "\n", jdbc.queryForList("EXPLAIN SELECT * FROM minduel.deletion_tombstone " + predicate, String.class));
    }

    private static String migrationLocations() {
        Path current = Path.of("").toAbsolutePath();
        while (current != null) {
            Path application = current.resolve("backend/application/src/main/resources/db/migration");
            Path identity = current.resolve("backend/identity/src/main/resources/db/migration");
            if (Files.isDirectory(application) && Files.isDirectory(identity)) {
                return "filesystem:" + application.toAbsolutePath().toString().replace('\\', '/')
                        + ",filesystem:" + identity.toAbsolutePath().toString().replace('\\', '/')
                        + ",classpath:db/migration";
            }
            current = current.getParent();
        }
        throw new IllegalStateException("Cannot locate prerequisite database migrations");
    }

    private static final Instant REQUESTED = Instant.parse("2026-07-18T12:00:00Z");
    private static final Instant DUE = REQUESTED.plusSeconds(86400);
    private static final Instant COMPLETED = REQUESTED.plusSeconds(3600);
    private static final Instant CREATED = COMPLETED.plusSeconds(1);
    private static final Instant EXPIRES = CREATED.plusSeconds(35L * 24 * 3600);

    private record Fixture(UUID accountId, UUID requestId) {}

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @EntityScan(basePackageClasses = DeletionTombstoneEntity.class)
    @EnableJpaRepositories(basePackageClasses = SpringDataDeletionTombstoneRepository.class)
    static class PersistenceTestConfiguration {}
}
