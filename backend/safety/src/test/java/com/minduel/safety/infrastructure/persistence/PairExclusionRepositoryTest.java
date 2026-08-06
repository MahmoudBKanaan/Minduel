package com.minduel.safety.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minduel.safety.domain.PairExclusion;
import com.minduel.safety.domain.PairExclusionRepository;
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
@ContextConfiguration(classes = PairExclusionRepositoryTest.PersistenceTestConfiguration.class)
@Import(PairExclusionRepositoryAdapter.class)
@Testcontainers
class PairExclusionRepositoryTest {
    private static final DockerImageName POSTGRES_18 = DockerImageName.parse(
                    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938")
            .asCompatibleSubstituteFor("postgres");

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer(POSTGRES_18)
            .withDatabaseName("minduel_pair_exclusion_repository")
            .withUsername("postgres")
            .withPassword("test-only");

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        SafetyRepositoryMigrations.migrate(postgres);
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("spring.flyway.locations", PairExclusionRepositoryTest::migrationLocations);
        registry.add("spring.flyway.enabled", () -> "false");
    }

    @Autowired
    private PairExclusionRepositoryAdapter exclusions;

    @Autowired
    private DataSource dataSource;

    @Test
    void recordsAndQueriesActiveDomainExclusions() {
        Fixture fixture = insertCase();
        PairExclusion exclusion = exclusion(fixture, UUID.randomUUID(), true, null);
        exclusions.record(exclusion);
        assertThat(exclusions.findById(exclusion.id())).contains(exclusion);
        assertThat(exclusions.findActivePair(fixture.low(), fixture.high())).contains(exclusion);
        assertThat(exclusions.findActiveForAccount(fixture.low(), CREATED.plusSeconds(1)))
                .containsExactly(exclusion);
        assertThat(exclusions.findActiveForAccount(fixture.high(), CREATED.plusSeconds(1)))
                .containsExactly(exclusion);
        assertThat(exclusions.findSourceCaseExclusions(fixture.caseId())).containsExactly(exclusion);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void foreignKeysCanonicalOrderAndExpiryConstraintsAreEnforced() {
        Fixture fixture = insertCase();
        assertInvalid(UUID.randomUUID(), fixture.high(), fixture.caseId(), true, CREATED, null);
        assertInvalid(fixture.low(), UUID.randomUUID(), fixture.caseId(), true, CREATED, null);
        assertInvalid(fixture.low(), fixture.high(), UUID.randomUUID(), true, CREATED, null);
        assertInvalid(fixture.high(), fixture.low(), fixture.caseId(), true, CREATED, null);
        assertInvalid(fixture.low(), fixture.low(), fixture.caseId(), true, CREATED, null);
        assertInvalid(fixture.low(), fixture.high(), fixture.caseId(), true, CREATED, CREATED.minusSeconds(1));
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void uniqueActivePairAndConcurrentInsertsAreForbidden() throws Exception {
        Fixture fixture = insertCase();
        exclusions.record(exclusion(fixture, UUID.randomUUID(), true, null));
        assertThatThrownBy(() -> exclusions.record(exclusion(fixture, UUID.randomUUID(), true, null)))
                .isInstanceOf(DataIntegrityViolationException.class);

        Fixture concurrent = insertCase();
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> recordAfter(start, exclusion(concurrent, UUID.randomUUID(), true, null)));
            var second =
                    executor.submit(() -> recordAfter(start, exclusion(concurrent, UUID.randomUUID(), true, null)));
            start.countDown();
            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }

        Fixture inactiveAllowed = insertCase();
        exclusions.record(exclusion(inactiveAllowed, UUID.randomUUID(), false, null));
        exclusions.record(exclusion(inactiveAllowed, UUID.randomUUID(), true, null));
        assertThat(exclusions.findActivePair(inactiveAllowed.low(), inactiveAllowed.high()))
                .isPresent();
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void optimisticDeactivateAllowsOneWriterAndRejectsStaleState() throws Exception {
        PairExclusion exclusion = exclusions.record(exclusion(insertCase(), UUID.randomUUID(), true, null));
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> deactivateAfter(start, exclusion.id(), exclusion.createdAt()));
            var second = executor.submit(() -> deactivateAfter(start, exclusion.id(), exclusion.createdAt()));
            start.countDown();
            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
        assertThat(exclusions.deactivate(exclusion.id(), exclusion.createdAt())).isFalse();
        assertThat(exclusions.findActivePair(exclusion.accountLow(), exclusion.accountHigh()))
                .isEmpty();
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void primaryQueriesHaveSupportingIndexes() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("SET enable_seqscan = off");
        assertThat(explain(
                        jdbc,
                        "WHERE active AND account_low='00000000-0000-0000-0000-000000000001' "
                                + "AND account_high='00000000-0000-0000-0000-000000000002'"))
                .contains("uq_pair_exclusion_active_pair");
        assertThat(explain(jdbc, "WHERE active AND expires_at IS NOT NULL ORDER BY expires_at"))
                .contains("idx_pair_exclusion_active_expiry");
        assertThat(explain(jdbc, "WHERE source_case_id='00000000-0000-0000-0000-000000000001'"))
                .contains("idx_pair_exclusion_source_case");
    }

    @Test
    void repositoryBoundaryExposesOnlyDomainOperations() {
        assertThat(PairExclusionRepository.class.getDeclaredMethods())
                .extracting(Method::getName)
                .containsExactlyInAnyOrder(
                        "record",
                        "findById",
                        "findActivePair",
                        "findActiveForAccount",
                        "findSourceCaseExclusions",
                        "deactivate");
        assertThat(PairExclusionRepository.class.getDeclaredMethods())
                .allSatisfy(method -> assertThat(method.getReturnType()).isNotEqualTo(PairExclusionEntity.class));
    }

    private boolean recordAfter(CountDownLatch start, PairExclusion exclusion) throws InterruptedException {
        start.await();
        try {
            exclusions.record(exclusion);
            return true;
        } catch (DataIntegrityViolationException expected) {
            return false;
        }
    }

    private boolean deactivateAfter(CountDownLatch start, UUID id, Instant createdAt) throws InterruptedException {
        start.await();
        return exclusions.deactivate(id, createdAt);
    }

    private void assertInvalid(UUID low, UUID high, UUID caseId, boolean active, Instant createdAt, Instant expiresAt) {
        assertThatThrownBy(() -> new JdbcTemplate(dataSource)
                        .update(
                                """
                        INSERT INTO minduel.pair_exclusion
                            (id,account_low,account_high,source_case_id,active,created_at,expires_at)
                        VALUES (?,?,?,?,?,?,?)
                        """,
                                UUID.randomUUID(),
                                low,
                                high,
                                caseId,
                                active,
                                SafetyRepositoryMigrations.timestamp(createdAt),
                                SafetyRepositoryMigrations.timestamp(expiresAt)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private Fixture insertCase() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        UUID reporter = UUID.randomUUID();
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        while (first.equals(second)) {
            second = UUID.randomUUID();
        }
        UUID low = first.toString().compareTo(second.toString()) < 0 ? first : second;
        UUID high = first.toString().compareTo(second.toString()) < 0 ? second : first;
        UUID actor = UUID.randomUUID();
        UUID report = UUID.randomUUID();
        UUID moderationCase = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO minduel.account (id,status)
                VALUES (?,'ACTIVE'),(?,'ACTIVE'),(?,'ACTIVE'),(?,'ACTIVE')
                """, reporter, low, high, actor);
        jdbc.update("""
                INSERT INTO minduel.report
                    (id,reporter_account_id,target_account_id,reason_code,severity,status,created_at)
                VALUES (?,?,?,'ABUSE','HIGH','TRIAGED',?)
                """, report, reporter, high, SafetyRepositoryMigrations.timestamp(CREATED.minusSeconds(2)));
        jdbc.update(
                """
                INSERT INTO minduel.moderation_case
                    (id,primary_report_id,assigned_to,state,priority,version,opened_at,due_at)
                VALUES (?,?,?,'IN_REVIEW','HIGH',0,?,?)
                """,
                moderationCase,
                report,
                actor,
                SafetyRepositoryMigrations.timestamp(CREATED.minusSeconds(1)),
                SafetyRepositoryMigrations.timestamp(CREATED.plusSeconds(3600)));
        return new Fixture(moderationCase, low, high);
    }

    private static PairExclusion exclusion(Fixture fixture, UUID id, boolean active, Instant expiresAt) {
        return new PairExclusion(id, fixture.low(), fixture.high(), fixture.caseId(), active, CREATED, expiresAt);
    }

    private static String explain(JdbcTemplate jdbc, String predicate) {
        return String.join(
                "\n", jdbc.queryForList("EXPLAIN SELECT * FROM minduel.pair_exclusion " + predicate, String.class));
    }

    private static String migrationLocations() {
        Path current = Path.of("").toAbsolutePath();
        while (current != null) {
            Path application = current.resolve("backend/application/src/main/resources/db/migration");
            Path identity = current.resolve("backend/identity/src/main/resources/db/migration");
            Path catalogue = current.resolve("backend/catalogue/src/main/resources/db/migration");
            Path matchmaking = current.resolve("backend/matchmaking/src/main/resources/db/migration");
            Path battle = current.resolve("backend/battle/src/main/resources/db/migration");
            if (Files.isDirectory(application)
                    && Files.isDirectory(identity)
                    && Files.isDirectory(catalogue)
                    && Files.isDirectory(matchmaking)
                    && Files.isDirectory(battle)) {
                return locations(application, identity, catalogue, matchmaking, battle);
            }
            current = current.getParent();
        }
        throw new IllegalStateException("Cannot locate prerequisite database migrations");
    }

    private static String locations(Path application, Path identity, Path catalogue, Path matchmaking, Path battle) {
        return "filesystem:" + application.toAbsolutePath().toString().replace('\\', '/')
                + ",filesystem:" + identity.toAbsolutePath().toString().replace('\\', '/')
                + ",filesystem:" + catalogue.toAbsolutePath().toString().replace('\\', '/')
                + ",filesystem:" + matchmaking.toAbsolutePath().toString().replace('\\', '/')
                + ",filesystem:" + battle.toAbsolutePath().toString().replace('\\', '/')
                + ",classpath:db/migration";
    }

    private static final Instant CREATED = Instant.parse("2026-07-18T12:00:00Z");

    private record Fixture(UUID caseId, UUID low, UUID high) {}

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @EntityScan(basePackageClasses = PairExclusionEntity.class)
    @EnableJpaRepositories(basePackageClasses = SpringDataPairExclusionRepository.class)
    static class PersistenceTestConfiguration {}
}
