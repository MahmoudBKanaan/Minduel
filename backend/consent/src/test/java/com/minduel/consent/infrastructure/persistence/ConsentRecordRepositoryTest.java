package com.minduel.consent.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minduel.consent.domain.ConsentRecord;
import com.minduel.consent.domain.ConsentRecordRepository;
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
import org.springframework.dao.DataAccessException;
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
@Import(ConsentRecordRepositoryAdapter.class)
@Testcontainers
class ConsentRecordRepositoryTest {
    private static final DockerImageName POSTGRES_18 = DockerImageName.parse(
                    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938")
            .asCompatibleSubstituteFor("postgres");

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer(POSTGRES_18)
            .withDatabaseName("minduel_consent_record_repository")
            .withUsername("postgres")
            .withPassword("test-only");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        ConsentRepositoryMigrations.migrate(postgres, migrationLocations());
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("spring.flyway.locations", ConsentRecordRepositoryTest::migrationLocations);
    }

    @Autowired
    private ConsentRecordRepositoryAdapter records;

    @Autowired
    private DataSource dataSource;

    @Test
    void insertsAndQueriesLatestAndHistoricalConsent() {
        UUID accountId = insertAccount();
        ConsentRecord accepted = records.record(consent(UUID.randomUUID(), accountId, "ACCEPT"));

        assertThat(records.findLatest(accountId, "TERMS"))
                .map(ConsentRecord::id)
                .contains(accepted.id());
        assertThat(records.findHistory(accountId, "TERMS"))
                .extracting(ConsentRecord::id)
                .containsExactly(accepted.id());
    }

    @Test
    void decisionAndEvidenceConstraintsAreEnforced() {
        UUID accountId = insertAccount();
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);

        assertThatThrownBy(() -> jdbc.update("""
                        INSERT INTO minduel.consent_record
                            (id, account_id, consent_type, decision, language, recorded_at, source, evidence_json)
                        VALUES (?, ?, 'TERMS', 'MAYBE', 'en', CURRENT_TIMESTAMP, 'ANDROID', '[]'::jsonb)
                        """, UUID.randomUUID(), accountId))
                .isInstanceOfAny(DataIntegrityViolationException.class, PersistenceException.class);
    }

    @Test
    void duplicateConsentIdentifierIsForbidden() {
        UUID accountId = insertAccount();
        ConsentRecord consent = consent(UUID.randomUUID(), accountId, "ACCEPT");
        records.record(consent);

        assertThatThrownBy(() -> records.record(consent))
                .isInstanceOfAny(DataIntegrityViolationException.class, PersistenceException.class);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentDuplicateRecordPermitsExactlyOneWinner() throws Exception {
        UUID accountId = insertAccount();
        UUID recordId = UUID.randomUUID();
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> attemptRecord(start, recordId, accountId));
            var second = executor.submit(() -> attemptRecord(start, recordId, accountId));
            start.countDown();

            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
    }

    @Test
    void databaseRejectsUpdateOfRecordedConsent() {
        UUID accountId = insertAccount();
        ConsentRecord consent = records.record(consent(UUID.randomUUID(), accountId, "ACCEPT"));

        assertThatThrownBy(() -> new JdbcTemplate(dataSource)
                        .update("UPDATE minduel.consent_record SET decision='WITHDRAW' WHERE id=?", consent.id()))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void databaseRejectsDeletionOfRecordedConsent() {
        UUID accountId = insertAccount();
        ConsentRecord consent = records.record(consent(UUID.randomUUID(), accountId, "ACCEPT"));

        assertThatThrownBy(() -> new JdbcTemplate(dataSource)
                        .update("DELETE FROM minduel.consent_record WHERE id=?", consent.id()))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void primaryHistoryQueryUsesAccountTypeRecordedIndex() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("SET LOCAL enable_seqscan = off");
        String plan = String.join(
                "\n",
                jdbc.queryForList(
                        "EXPLAIN SELECT * FROM minduel.consent_record "
                                + "WHERE account_id='018f6f5e-7b2c-7a41-8f6a-9d49f2d81c30'::uuid "
                                + "AND consent_type='TERMS' "
                                + "ORDER BY recorded_at DESC",
                        String.class));

        assertThat(plan).contains("idx_consent_record_account_type_recorded");
    }

    @Test
    void immutableHistoryHasNoOptimisticUpdateCommand() {
        assertThat(Arrays.stream(ConsentRecordRepository.class.getMethods()).map(Method::getName))
                .doesNotContain("update", "save", "delete");
    }

    private boolean attemptRecord(CountDownLatch start, UUID recordId, UUID accountId) throws InterruptedException {
        start.await();
        try {
            records.record(consent(recordId, accountId, "ACCEPT"));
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

    private static ConsentRecord consent(UUID id, UUID accountId, String decision) {
        return new ConsentRecord(
                id,
                accountId,
                "TERMS",
                Optional.empty(),
                decision,
                "en",
                Instant.parse("2026-07-18T12:00:00Z"),
                "ANDROID",
                "{\"screen\":\"consent\"}");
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
