package com.minduel.consent.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minduel.consent.domain.AdultEligibility;
import com.minduel.consent.domain.AdultEligibilityRepository;
import jakarta.persistence.PersistenceException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Arrays;
import java.util.Optional;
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
@ContextConfiguration(classes = PolicyDocumentRepositoryTest.PersistenceTestConfiguration.class)
@Import(AdultEligibilityRepositoryAdapter.class)
@Testcontainers
class AdultEligibilityRepositoryTest {
    private static final DockerImageName POSTGRES_18 = DockerImageName.parse(
                    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938")
            .asCompatibleSubstituteFor("postgres");

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer(POSTGRES_18)
            .withDatabaseName("minduel_adult_eligibility_repository")
            .withUsername("postgres")
            .withPassword("test-only");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        ConsentRepositoryMigrations.migrate(postgres, migrationLocations());
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("spring.flyway.locations", AdultEligibilityRepositoryTest::migrationLocations);
    }

    @Autowired
    private AdultEligibilityRepositoryAdapter eligibility;

    @Autowired
    private DataSource dataSource;

    @Test
    void insertsFindsAndEvaluatesCurrentEligibility() {
        UUID accountId = insertAccount();
        AdultEligibility established = eligibility.establish(eligibility(accountId, true, 0));
        Instant checkAt = established.verifiedAt().plusSeconds(1);

        assertThat(eligibility.findByAccountId(accountId)).contains(established);
        assertThat(eligibility.isEligibleAt(accountId, checkAt)).isTrue();
    }

    @Test
    void expiryAndOwnerConstraintsAreEnforced() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);

        assertThatThrownBy(() -> jdbc.update("""
                        INSERT INTO minduel.adult_eligibility
                            (account_id, eligible, method, verified_at, expires_at)
                        VALUES (?, true, 'PROVIDER', ?::timestamptz, ?::timestamptz)
                        """, UUID.randomUUID(), "2026-07-18T12:00:00Z", "2026-07-18T11:59:59Z"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void duplicateAccountEligibilityIsForbidden() {
        UUID accountId = insertAccount();
        eligibility.establish(eligibility(accountId, true, 0));

        assertThatThrownBy(() -> eligibility.establish(eligibility(accountId, false, 1)))
                .isInstanceOfAny(DataIntegrityViolationException.class, PersistenceException.class);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentInitialVerificationPermitsExactlyOneWinner() throws Exception {
        UUID accountId = insertAccount();
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> attemptEstablish(start, accountId));
            var second = executor.submit(() -> attemptEstablish(start, accountId));
            start.countDown();

            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
    }

    @Test
    void newerVerificationWinsAndStaleVerificationIsRejected() {
        UUID accountId = insertAccount();
        eligibility.establish(eligibility(accountId, true, 0));

        assertThat(eligibility.replaceIfNewer(eligibility(accountId, false, 60)))
                .isTrue();
        assertThat(eligibility.replaceIfNewer(eligibility(accountId, true, 30))).isFalse();
        assertThat(eligibility.findByAccountId(accountId))
                .map(AdultEligibility::eligible)
                .contains(false);
    }

    @Test
    void primaryAndExpiryQueriesUseApprovedIndexes() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("SET LOCAL enable_seqscan = off");
        String accountPlan = String.join(
                "\n",
                jdbc.queryForList(
                        "EXPLAIN SELECT * FROM minduel.adult_eligibility "
                                + "WHERE account_id='018f6f5e-7b2c-7a41-8f6a-9d49f2d81c30'::uuid",
                        String.class));
        String expiryPlan = String.join(
                "\n",
                jdbc.queryForList(
                        "EXPLAIN SELECT * FROM minduel.adult_eligibility WHERE expires_at < CURRENT_TIMESTAMP",
                        String.class));

        assertThat(accountPlan).contains("adult_eligibility_pkey");
        assertThat(expiryPlan).contains("idx_adult_eligibility_expires");
    }

    @Test
    void compareAndSetReplacementSubstitutesForAbsentVersionColumn() {
        assertThat(Arrays.stream(AdultEligibilityRepository.class.getMethods()).map(Method::getName))
                .contains("replaceIfNewer")
                .doesNotContain("update", "save", "delete");
    }

    private boolean attemptEstablish(CountDownLatch start, UUID accountId) throws InterruptedException {
        start.await();
        try {
            eligibility.establish(eligibility(accountId, true, 0));
            return true;
        } catch (DataIntegrityViolationException | PersistenceException expected) {
            return false;
        }
    }

    private UUID insertAccount() {
        UUID accountId = UUID.randomUUID();
        new JdbcTemplate(dataSource).update("INSERT INTO minduel.account (id, status) VALUES (?, 'ACTIVE')", accountId);
        return accountId;
    }

    private static AdultEligibility eligibility(UUID accountId, boolean eligible, long offsetSeconds) {
        Instant verifiedAt = Instant.parse("2026-07-18T12:00:00Z").plusSeconds(offsetSeconds);
        return new AdultEligibility(
                accountId,
                eligible,
                "PROVIDER_ASSERTION",
                verifiedAt,
                Optional.of(verifiedAt.plusSeconds(86400)),
                Optional.of("evidence://adult-check/opaque"));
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
}
