package com.minduel.identity.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minduel.identity.domain.Account;
import com.minduel.identity.domain.AccountStatus;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

@DataJpaTest(properties = {"spring.jpa.hibernate.ddl-auto=validate"})
@ContextConfiguration(classes = AccountRepositoryTest.PersistenceTestConfiguration.class)
@Import(AccountRepositoryAdapter.class)
@Testcontainers
class AccountRepositoryTest {
    private static final DockerImageName POSTGRES_18 = DockerImageName.parse(
                    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938")
            .asCompatibleSubstituteFor("postgres");

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer(POSTGRES_18)
            .withDatabaseName("minduel_identity_repository")
            .withUsername("postgres")
            .withPassword("test-only");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        IdentityRepositoryMigrations.migrate(postgres, migrationLocations());
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("spring.flyway.locations", AccountRepositoryTest::migrationLocations);
    }

    @Autowired
    private AccountRepositoryAdapter accounts;

    @Autowired
    private DataSource dataSource;

    @Test
    void insertsAndFindsAccountsUsingDomainTypesOnly() {
        Instant now = Instant.parse("2026-07-18T12:00:00Z");
        Account created = accounts.create(Account.active(UUID.randomUUID(), now));

        assertThat(accounts.findById(created.id())).contains(created);
        assertThat(accounts.findByStatus(AccountStatus.ACTIVE)).contains(created);
    }

    @Test
    void databaseStatusConstraintRejectsUnknownValues() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);

        assertThatThrownBy(() -> jdbc.update(
                        "INSERT INTO minduel.account (id, status) VALUES (?, ?)", UUID.randomUUID(), "UNKNOWN"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void duplicateAccountIdentifierIsForbidden() {
        Instant now = Instant.parse("2026-07-18T12:00:00Z");
        Account account = Account.active(UUID.randomUUID(), now);
        accounts.create(account);

        assertThatThrownBy(() -> accounts.create(account)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void staleConcurrentUpdateIsRejectedByOptimisticVersion() {
        Instant now = Instant.parse("2026-07-18T12:00:00Z");
        Account original = accounts.create(Account.active(UUID.randomUUID(), now));
        Account firstWriter = copyWithStatus(original, AccountStatus.RESTRICTED, now.plusSeconds(1));
        Account staleWriter = copyWithStatus(original, AccountStatus.SUSPENDED, now.plusSeconds(2));

        Account updated = accounts.update(firstWriter);

        assertThat(updated.version()).isGreaterThan(original.version());
        assertThatThrownBy(() -> accounts.update(staleWriter)).isInstanceOf(OptimisticLockingFailureException.class);
    }

    @Test
    void primaryStatusQueryUsesStatusIndex() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("SET LOCAL enable_seqscan = off");

        String plan = String.join(
                "\n", jdbc.queryForList("EXPLAIN SELECT * FROM minduel.account WHERE status = 'ACTIVE'", String.class));

        assertThat(plan).contains("idx_account_status");
    }

    private static Account copyWithStatus(Account source, AccountStatus status, Instant updatedAt) {
        return new Account(
                source.id(),
                status,
                source.createdAt(),
                updatedAt,
                Optional.empty(),
                Optional.empty(),
                source.version());
    }

    private static String migrationLocations() {
        Path current = Path.of("").toAbsolutePath();
        while (current != null) {
            Path fromRepository = current.resolve("backend/application/src/main/resources/db/migration");
            Path fromReactor = current.resolve("application/src/main/resources/db/migration");
            if (Files.isDirectory(fromRepository)) {
                return flywayLocations(fromRepository);
            }
            if (Files.isDirectory(fromReactor)) {
                return flywayLocations(fromReactor);
            }
            current = current.getParent();
        }
        throw new IllegalStateException("Cannot locate application database migrations");
    }

    private static String flywayLocations(Path foundationMigrations) {
        return "filesystem:"
                + foundationMigrations.toAbsolutePath().toString().replace('\\', '/')
                + ",classpath:db/migration";
    }

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @EntityScan(basePackageClasses = AccountEntity.class)
    @EnableJpaRepositories(basePackageClasses = SpringDataAccountRepository.class)
    static class PersistenceTestConfiguration {}
}
