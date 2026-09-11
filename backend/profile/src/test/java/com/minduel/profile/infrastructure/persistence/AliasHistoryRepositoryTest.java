package com.minduel.profile.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minduel.profile.domain.AliasHistory;
import com.minduel.profile.domain.AliasHistoryRepository;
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
@ContextConfiguration(classes = AvatarRepositoryTest.PersistenceTestConfiguration.class)
@Import(AliasHistoryRepositoryAdapter.class)
@Testcontainers
class AliasHistoryRepositoryTest {
    private static final DockerImageName POSTGRES_18 = DockerImageName.parse(
                    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938")
            .asCompatibleSubstituteFor("postgres");

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer(POSTGRES_18)
            .withDatabaseName("minduel_alias_history_repository")
            .withUsername("postgres")
            .withPassword("test-only");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        ProfileRepositoryMigrations.migrate(postgres, migrationLocations());
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("spring.flyway.locations", AliasHistoryRepositoryTest::migrationLocations);
    }

    @Autowired
    private AliasHistoryRepositoryAdapter history;

    @Autowired
    private DataSource dataSource;

    @Test
    void insertsEncryptedValuesAndReturnsAccountHistoryNewestFirst() {
        UUID accountId = insertAccount();
        AliasHistory older = entry(UUID.randomUUID(), accountId, "2026-07-18T10:00:00Z");
        AliasHistory newer = entry(UUID.randomUUID(), accountId, "2026-07-18T11:00:00Z");

        history.append(older);
        history.append(newer);

        assertThat(history.findRecentByAccount(accountId))
                .extracting(AliasHistory::id)
                .containsExactly(newer.id(), older.id());
        assertThat(new JdbcTemplate(dataSource)
                        .queryForObject(
                                "SELECT octet_length(alias_ciphertext) FROM minduel.alias_history WHERE id=?",
                                Integer.class,
                                newer.id()))
                .isEqualTo(4);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void ownerEncryptedMaterialAndReasonConstraintsAreEnforced() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        UUID accountId = insertAccount();

        assertInvalidInsert(jdbc, accountId, new byte[0], bytes(5), "USER_CHANGE");
        assertInvalidInsert(jdbc, accountId, bytes(4), new byte[0], "USER_CHANGE");
        assertInvalidInsert(jdbc, accountId, bytes(4), bytes(5), " ");
        assertInvalidInsert(jdbc, UUID.randomUUID(), bytes(4), bytes(5), "USER_CHANGE");
    }

    @Test
    void duplicateLookupHashesArePermittedBecauseThisIsChronologicalHistory() {
        UUID accountId = insertAccount();
        AliasHistory first = history.append(entry(UUID.randomUUID(), accountId, "2026-07-18T10:00:00Z"));
        AliasHistory second = history.append(entry(UUID.randomUUID(), accountId, "2026-07-18T11:00:00Z"));

        assertThat(history.findRecentByAccount(accountId))
                .extracting(AliasHistory::id)
                .containsExactly(second.id(), first.id());
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentHistoryAppendsAreBothPreserved() throws Exception {
        UUID accountId = insertAccount();
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> appendAfter(start, accountId));
            var second = executor.submit(() -> appendAfter(start, accountId));
            start.countDown();

            assertThat(Arrays.asList(first.get(), second.get())).containsOnly(true);
            assertThat(history.findRecentByAccount(accountId)).hasSize(2);
        }
    }

    @Test
    void primaryAccountHistoryQueryUsesChronologicalIndex() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("SET LOCAL enable_seqscan = off");
        String plan = String.join(
                "\n",
                jdbc.queryForList(
                        "EXPLAIN SELECT * FROM minduel.alias_history "
                                + "WHERE account_id='018f6f5e-7b2c-7a41-8f6a-9d49f2d81c30'::uuid "
                                + "ORDER BY changed_at DESC",
                        String.class));

        assertThat(plan).contains("idx_alias_history_account_changed");
    }

    @Test
    void immutableHistoryHasNoOptimisticUpdateOrGenericMutationSurface() {
        assertThat(Arrays.stream(AliasHistoryRepository.class.getMethods()).map(Method::getName))
                .contains("append", "findRecentByAccount")
                .doesNotContain("update", "save", "delete");
    }

    private boolean appendAfter(CountDownLatch start, UUID accountId) throws InterruptedException {
        start.await();
        history.append(entry(UUID.randomUUID(), accountId, "2026-07-18T12:00:00Z"));
        return true;
    }

    private void assertInvalidInsert(
            JdbcTemplate jdbc, UUID accountId, byte[] ciphertext, byte[] lookupHash, String reason) {
        assertThatThrownBy(() -> jdbc.update("""
                        INSERT INTO minduel.alias_history
                            (id, account_id, alias_ciphertext, alias_lookup_hash, reason)
                        VALUES (?, ?, ?, ?, ?)
                        """, UUID.randomUUID(), accountId, ciphertext, lookupHash, reason))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private UUID insertAccount() {
        UUID accountId = UUID.randomUUID();
        new JdbcTemplate(dataSource).update("INSERT INTO minduel.account (id, status) VALUES (?, 'ACTIVE')", accountId);
        return accountId;
    }

    private static AliasHistory entry(UUID id, UUID accountId, String changedAt) {
        return new AliasHistory(id, accountId, bytes(4), bytes(5), Instant.parse(changedAt), "USER_CHANGE");
    }

    private static byte[] bytes(int length) {
        byte[] value = new byte[length];
        Arrays.fill(value, (byte) 7);
        return value;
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
